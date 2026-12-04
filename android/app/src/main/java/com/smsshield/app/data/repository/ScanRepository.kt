package com.smsshield.app.data.repository

import android.content.Context
import android.util.Log
import com.smsshield.app.data.local.AppDatabase
import com.smsshield.app.data.local.DeferredPayloadCipher
import com.smsshield.app.data.local.DeferredScanEntity
import com.smsshield.app.data.local.ScanRecordEntity
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.remote.ApiClient
import com.smsshield.app.data.remote.BackendConnectionManager
import com.smsshield.app.service.AlertNotificationManager
import com.smsshield.app.service.BackendRecoveryWorker
import com.smsshield.domain.filter.OtpDetector
import com.smsshield.domain.heuristic.OfflineHeuristicEngine
import com.smsshield.domain.model.*
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.util.UUID

/**
 * Central repository managing online backend AI scans, automatic offline heuristic fallback,
 * optional encrypted deferred cloud verification, and privacy-preserving Room persistence.
 */
class ScanRepository(
    private val context: Context,
    private val database: AppDatabase = AppDatabase.getDatabase(context),
    private val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(context),
    private val connectionManager: BackendConnectionManager? = null
) {

    companion object {
        private const val TAG = "ScanRepository"
        private const val MAX_DEFERRED_QUEUE_SIZE = 25
        private const val DEFERRED_TTL_MS = 24 * 60 * 60 * 1000L // 24 hours
    }

    private fun resolveConnectionManager(): BackendConnectionManager? {
        return connectionManager ?: try {
            BackendConnectionManager.getInstance(context)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun scanMessage(
        messageText: String,
        sourceType: String = "manual_paste",
        sourcePackage: String? = null
    ): Result<ScanItem> {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }.trim()
        val scrubbedForNetwork = OtpDetector.redactSensitiveSecrets(messageText)
        val mgr = resolveConnectionManager()

        val startedMs = System.currentTimeMillis()
        return try {
            val api = ApiClient.getApi(baseUrl)
            val response = api.scanMessage(
                MessageScanApiRequest(
                    message_text = scrubbedForNetwork,
                    source_type = sourceType,
                    source_package = sourcePackage
                )
            )
            val latencyMs = System.currentTimeMillis() - startedMs
            mgr?.notifyScanSuccess(baseUrl, latencyMs)

            val classification = try {
                SecurityClassification.valueOf(response.classification.uppercase())
            } catch (_: Exception) {
                SecurityClassification.UNKNOWN
            }

            val item = ScanItem(
                id = response.scan_id,
                timestamp = System.currentTimeMillis(),
                classification = classification,
                riskScore = response.risk_score,
                confidence = response.confidence,
                urlCount = response.extracted_urls.size,
                extractedUrls = response.extracted_urls,
                detectionReasons = response.reasons,
                recommendation = response.recommendation,
                sourceCategory = sourceType,
                explanation = response.explanation,
                scannedText = messageText,
                payloadType = "sms_message",
                analysisSource = AnalysisSource.CLOUD_AI,
                isVerifiedByCloud = true
            )

            // Persist minimal scan metadata (zero raw SMS text in Room)
            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(item))
            preferencesRepository.recordLastSuccessfulScan(item.timestamp)
            Log.i(TAG, "Cloud AI scan completed: ${item.classification} (Score: ${item.riskScore}, ${latencyMs}ms)")
            Result.success(item)

        } catch (e: Exception) {
            Log.w(TAG, "Cloud backend scan unavailable (${e.javaClass.simpleName}); activating local offline assessment.")
            mgr?.notifyScanFailure(baseUrl, e)

            if (!prefs.offlineFallbackEnabled) {
                return Result.failure(e)
            }

            val shouldQueueDeferred = prefs.deferredCloudAnalysisEnabled &&
                !isPermanentClientError(e) &&
                scrubbedForNetwork.isNotBlank()

            val fallbackItem = evaluateOfflineFallback(
                text = messageText,
                sourceType = sourceType,
                pendingCloudSync = shouldQueueDeferred
            )
            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(fallbackItem))
            preferencesRepository.recordLastSuccessfulScan(fallbackItem.timestamp)

            if (shouldQueueDeferred) {
                enqueueDeferredScan(
                    scanId = fallbackItem.id,
                    scrubbedText = scrubbedForNetwork,
                    sourceType = sourceType,
                    sourcePackage = sourcePackage
                )
                try {
                    BackendRecoveryWorker.enqueueExpeditedRecovery(context)
                } catch (_: Exception) { }
            }

            Result.success(fallbackItem)
        }
    }

    suspend fun scanUrl(url: String): Result<UrlScanApiResponse> {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }.trim()
        val mgr = resolveConnectionManager()
        val startedMs = System.currentTimeMillis()

        return try {
            val api = ApiClient.getApi(baseUrl)
            val response = api.scanUrl(UrlScanApiRequest(url = url))
            mgr?.notifyScanSuccess(baseUrl, System.currentTimeMillis() - startedMs)

            val classification = when (response.final_url_classification.lowercase()) {
                "malicious" -> SecurityClassification.MALICIOUS
                "suspicious" -> SecurityClassification.SUSPICIOUS
                "benign", "safe" -> SecurityClassification.SAFE
                else -> SecurityClassification.UNKNOWN
            }

            val item = ScanItem(
                id = response.scan_id,
                timestamp = System.currentTimeMillis(),
                classification = classification,
                riskScore = response.risk_score,
                confidence = 0.90,
                urlCount = 1,
                extractedUrls = listOf(response.normalized_url),
                detectionReasons = response.evidence,
                recommendation = response.recommendation,
                sourceCategory = "url_inspect",
                analysisSource = AnalysisSource.CLOUD_AI,
                isVerifiedByCloud = true
            )
            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(item))
            preferencesRepository.recordLastSuccessfulScan(item.timestamp)
            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "URL scan failed: ${e.message}")
            mgr?.notifyScanFailure(baseUrl, e)
            Result.failure(e)
        }
    }

    suspend fun scanQr(qrContent: String): Result<ScanItem> {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }.trim()
        val mgr = resolveConnectionManager()
        val startedMs = System.currentTimeMillis()

        return try {
            val api = ApiClient.getApi(baseUrl)
            val response = api.scanQr(QrScanApiRequest(qr_content = qrContent))
            mgr?.notifyScanSuccess(baseUrl, System.currentTimeMillis() - startedMs)

            val classification = try {
                SecurityClassification.valueOf(response.classification.uppercase())
            } catch (_: Exception) {
                SecurityClassification.UNKNOWN
            }

            val item = ScanItem(
                id = response.scan_id,
                timestamp = System.currentTimeMillis(),
                classification = classification,
                riskScore = response.risk_score,
                confidence = response.confidence,
                urlCount = if (response.payload_type == "url") 1 else 0,
                extractedUrls = if (response.payload_type == "url") listOf(response.raw_content) else emptyList(),
                detectionReasons = response.reasons,
                recommendation = response.recommendation,
                sourceCategory = "qr_scan",
                explanation = response.explanation,
                upiDetails = response.parsed_upi,
                payloadType = response.payload_type,
                scannedText = response.raw_content,
                analysisSource = AnalysisSource.CLOUD_AI,
                isVerifiedByCloud = true
            )

            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(item))
            preferencesRepository.recordLastSuccessfulScan(item.timestamp)
            Result.success(item)
        } catch (e: Exception) {
            Log.w(TAG, "QR scan API failed (${e.javaClass.simpleName}); executing local offline fallback.")
            mgr?.notifyScanFailure(baseUrl, e)
            val fallbackItem = evaluateOfflineQrFallback(qrContent)
            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(fallbackItem))
            preferencesRepository.recordLastSuccessfulScan(fallbackItem.timestamp)
            Result.success(fallbackItem)
        }
    }

    suspend fun checkBackendHealth(): Boolean {
        val mgr = resolveConnectionManager()
        if (mgr != null) {
            return mgr.checkHealthSuspend(reason = "repository_health_check", force = true)
        }
        return try {
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }.trim()
            val api = ApiClient.getApi(baseUrl)
            val health = api.getHealth()
            health.isNotEmpty() && (health["status"] == "healthy" || health.containsKey("app_name") || health.containsKey("version"))
        } catch (e: Exception) {
            Log.d(TAG, "Backend health check failed: ${e.message}")
            false
        }
    }

    /**
     * Re-analyzes valid, short-lived, encrypted deferred scans once cloud connectivity returns,
     * updating the original scan record in-place without creating duplicates.
     */
    suspend fun syncDeferredScans(): Int {
        val deferredDao = database.deferredScanDao()
        val nowMs = System.currentTimeMillis()
        deferredDao.deleteExpired(nowMs)

        val prefs = preferencesRepository.userPreferencesFlow.first()
        if (!prefs.deferredCloudAnalysisEnabled) {
            // Respect revocation immediately by purging queued items
            deferredDao.clearAll()
            return 0
        }

        val pending = deferredDao.getPendingValid(nowMs)
        if (pending.isEmpty()) return 0

        val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }.trim()
        val api = try {
            ApiClient.getApi(baseUrl)
        } catch (_: Exception) {
            return 0
        }

        var syncedCount = 0
        for (entry in pending) {
            val decryptedText = try {
                DeferredPayloadCipher.decrypt(entry.encryptedRedactedPayload)
            } catch (e: Exception) {
                Log.w(TAG, "Discarding undecryptable deferred entry ${entry.scanId}: ${e.message}")
                deferredDao.deleteById(entry.scanId)
                continue
            }

            try {
                val existingRecord = database.scanRecordDao().getScanById(entry.scanId)
                val response = api.scanMessage(
                    MessageScanApiRequest(
                        message_text = decryptedText,
                        source_type = entry.sourceType,
                        source_package = entry.sourcePackage
                    )
                )
                val newClass = try {
                    SecurityClassification.valueOf(response.classification.uppercase())
                } catch (_: Exception) {
                    SecurityClassification.UNKNOWN
                }

                val updatedItem = ScanItem(
                    id = entry.scanId, // preserve original ID -> prevents duplicate scan rows
                    timestamp = existingRecord?.timestamp ?: entry.createdAtMs,
                    classification = newClass,
                    riskScore = response.risk_score,
                    confidence = response.confidence,
                    urlCount = response.extracted_urls.size,
                    extractedUrls = response.extracted_urls,
                    detectionReasons = response.reasons,
                    recommendation = response.recommendation,
                    sourceCategory = entry.sourceType,
                    explanation = response.explanation,
                    payloadType = "sms_message",
                    analysisSource = AnalysisSource.CLOUD_AI,
                    isVerifiedByCloud = true
                )

                database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(updatedItem))
                deferredDao.deleteById(entry.scanId)
                syncedCount++

                // Only dispatch a new alert if risk escalated after cloud inspection
                val prevClass = existingRecord?.toDomain()?.classification
                val escalated = (prevClass == SecurityClassification.SAFE || prevClass == SecurityClassification.UNKNOWN) &&
                    (newClass == SecurityClassification.SUSPICIOUS || newClass == SecurityClassification.MALICIOUS)
                if (escalated && prefs.securityAlertsEnabled) {
                    AlertNotificationManager.showSecurityAlert(context, updatedItem)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Deferred cloud sync aborted temporarily: ${e.message}")
                break
            }
        }
        return syncedCount
    }

    suspend fun purgeExpiredRecords(retentionDays: Int): Int {
        val nowMs = System.currentTimeMillis()
        val cutoffMs = nowMs - (retentionDays.coerceAtLeast(1) * 24L * 60L * 60L * 1000L)
        database.deferredScanDao().deleteExpired(nowMs)
        return database.scanRecordDao().deleteScansOlderThan(cutoffMs)
    }

    private suspend fun enqueueDeferredScan(
        scanId: String,
        scrubbedText: String,
        sourceType: String,
        sourcePackage: String?
    ) {
        try {
            val dao = database.deferredScanDao()
            val nowMs = System.currentTimeMillis()
            dao.deleteExpired(nowMs)

            val hash = sha256Hex(scrubbedText)
            if (dao.findByContentHash(hash) != null) {
                return // deduplicate identical deferred message
            }

            val encrypted = DeferredPayloadCipher.encrypt(scrubbedText)
            val count = dao.countAll()
            if (count >= MAX_DEFERRED_QUEUE_SIZE) {
                dao.deleteOldest((count - MAX_DEFERRED_QUEUE_SIZE) + 1)
            }

            dao.upsert(
                DeferredScanEntity(
                    scanId = scanId,
                    contentHash = hash,
                    encryptedRedactedPayload = encrypted,
                    sourceType = sourceType,
                    sourcePackage = sourcePackage,
                    createdAtMs = nowMs,
                    expiresAtMs = nowMs + DEFERRED_TTL_MS
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "Skipping encrypted deferred enqueue: ${e.message}")
        }
    }

    private fun isPermanentClientError(error: Throwable): Boolean {
        return error is IllegalArgumentException ||
            (error is retrofit2.HttpException && RetryBackoffPolicy.isPermanentHttpError(error.code()))
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun evaluateOfflineQrFallback(qrContent: String): ScanItem {
        val lower = qrContent.lowercase().trim()
        val isUpi = lower.startsWith("upi://pay") || lower.startsWith("upi://")
        val isUrl = lower.startsWith("http://") || lower.startsWith("https://")

        val assessment = if (isUpi) {
            OfflineHeuristicEngine.evaluateUpiIntent(qrContent)
        } else {
            OfflineHeuristicEngine.evaluateSms(qrContent)
        }

        return ScanItem(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            classification = assessment.classification,
            riskScore = assessment.riskScore,
            confidence = assessment.confidence,
            urlCount = if (isUrl) 1 else assessment.extractedUrls.size,
            extractedUrls = if (isUrl) listOf(qrContent) else assessment.extractedUrls,
            detectionReasons = assessment.reasons,
            recommendation = assessment.recommendation,
            sourceCategory = "qr_scan",
            payloadType = if (isUpi) "upi_intent" else if (isUrl) "url" else "plain_text",
            scannedText = qrContent,
            analysisSource = AnalysisSource.LOCAL_OFFLINE,
            isVerifiedByCloud = false
        )
    }

    private fun evaluateOfflineFallback(
        text: String,
        sourceType: String,
        pendingCloudSync: Boolean
    ): ScanItem {
        val assessment = OfflineHeuristicEngine.evaluateSms(text)
        val source = if (pendingCloudSync) AnalysisSource.CLOUD_PENDING else AnalysisSource.LOCAL_OFFLINE

        return ScanItem(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            classification = assessment.classification,
            riskScore = assessment.riskScore,
            confidence = assessment.confidence,
            urlCount = assessment.extractedUrls.size,
            extractedUrls = assessment.extractedUrls,
            detectionReasons = assessment.reasons,
            recommendation = assessment.recommendation,
            sourceCategory = sourceType,
            scannedText = text,
            analysisSource = source,
            isVerifiedByCloud = false
        )
    }
}
