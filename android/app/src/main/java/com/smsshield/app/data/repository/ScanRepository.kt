package com.smsshield.app.data.repository

import android.content.Context
import android.util.Log
import com.smsshield.app.data.local.AppDatabase
import com.smsshield.app.data.local.ScanRecordEntity
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.remote.ApiClient
import com.smsshield.domain.heuristic.OfflineHeuristicEngine
import com.smsshield.domain.model.*
import com.smsshield.domain.parser.UrlExtractor
import kotlinx.coroutines.flow.first
import java.util.UUID

/**
 * Central repository managing online backend AI scans, offline fallback inspection,
 * and local Room database persistence.
 */
class ScanRepository(
    private val context: Context,
    private val database: AppDatabase = AppDatabase.getDatabase(context),
    private val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(context)
) {

    companion object {
        private const val TAG = "ScanRepository"
    }

    suspend fun scanMessage(
        messageText: String,
        sourceType: String = "manual_paste",
        sourcePackage: String? = null
    ): Result<ScanItem> {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }

        return try {
            val api = ApiClient.getApi(baseUrl)
            val response = api.scanMessage(
                MessageScanApiRequest(
                    message_text = messageText,
                    source_type = sourceType,
                    source_package = sourcePackage
                )
            )

            val classification = try {
                SecurityClassification.valueOf(response.classification.uppercase())
            } catch (e: Exception) {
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
                payloadType = "sms_message"
            )

            // Persist to local Room database (STRICT PRIVACY: zero raw SMS text)
            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(item))
            Log.i(TAG, "Online scan completed successfully: ${item.classification} (Score: ${item.riskScore})")
            Result.success(item)

        } catch (e: Exception) {
            Log.w(TAG, "Backend scan failed ($e); executing local defensive fallback assessment.")
            val fallbackItem = evaluateOfflineFallback(messageText, sourceType)
            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(fallbackItem))
            Result.success(fallbackItem)
        }
    }

    suspend fun scanUrl(url: String): Result<UrlScanApiResponse> {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }

        return try {
            val api = ApiClient.getApi(baseUrl)
            val response = api.scanUrl(UrlScanApiRequest(url = url))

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
                sourceCategory = "url_inspect"
            )
            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(item))
            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "URL scan failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun scanQr(qrContent: String): Result<ScanItem> {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }

        return try {
            val api = ApiClient.getApi(baseUrl)
            val response = api.scanQr(QrScanApiRequest(qr_content = qrContent))

            val classification = try {
                SecurityClassification.valueOf(response.classification.uppercase())
            } catch (e: Exception) {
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
                scannedText = response.raw_content
            )

            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(item))
            Result.success(item)
        } catch (e: Exception) {
            Log.w(TAG, "QR scan API failed ($e); executing local fallback.")
            val fallbackItem = evaluateOfflineQrFallback(qrContent)
            database.scanRecordDao().insertScan(ScanRecordEntity.fromDomain(fallbackItem))
            Result.success(fallbackItem)
        }
    }

    suspend fun checkBackendHealth(): Boolean {
        return try {
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val baseUrl = prefs.backendUrl.ifBlank { ApiClient.DEFAULT_BASE_URL }
            val api = ApiClient.getApi(baseUrl)
            val health = api.getHealth()
            health.isNotEmpty() && (health["status"] == "healthy" || health.containsKey("app_name") || health.containsKey("version"))
        } catch (e: Exception) {
            Log.d(TAG, "Backend health check failed: ${e.message}")
            false
        }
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
            scannedText = qrContent
        )
    }

    private fun evaluateOfflineFallback(text: String, sourceType: String): ScanItem {
        val assessment = OfflineHeuristicEngine.evaluateSms(text)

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
            scannedText = text
        )
    }
}

