package com.smsshield.app.service

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.smsshield.app.data.local.AppDatabase
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.remote.BackendConnectionManager
import com.smsshield.app.data.repository.ScanRepository
import com.smsshield.app.util.PermissionUtils
import com.smsshield.domain.alert.AlertDecisionEngine
import com.smsshield.domain.detector.DuplicateDetector
import com.smsshield.domain.detector.IngestionCheckResult
import com.smsshield.domain.registry.CollectRequestInfo
import com.smsshield.domain.registry.SupportedPaymentApps
import com.smsshield.domain.registry.SupportedSmsApps
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * Opt-in NotificationListenerService for continuous background security monitoring.
 *
 * Responsibilities:
 * 1. Verifies notification source against SupportedSmsApps and SupportedPaymentApps registries.
 * 2. Enforces user opt-in preferences (master guard, SMS toggle, payment app toggle).
 * 3. Extracts visible notification content defensively via NotificationParser.
 * 4. Deduplicates repeated notification triggers and applies ingestion throttling.
 * 5. Analyses threats using Cloud AI (if reachable) with immediate local offline heuristic fallback.
 * 6. Dispatches privacy-safe alerts and manages supported Android listener rebinding.
 */
class SMSNotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "SMSNotificationListener"

        @Volatile
        var isConnected: Boolean = false
            private set

        private val _listenerConnectedFlow = MutableStateFlow(false)
        val listenerConnectedFlow: StateFlow<Boolean> = _listenerConnectedFlow.asStateFlow()

        val SUPPORTED_SMS_PACKAGES = SupportedSmsApps.getAllSupported().map { it.packageName }.toSet()
        val SUPPORTED_PAYMENT_PACKAGES = SupportedPaymentApps.getAllSupported().map { it.packageName }.toSet()

        /**
         * Requests Android NotificationManagerService to rebind this listener if permission is granted.
         */
        fun requestRebindIfPermitted(context: Context) {
            try {
                if (PermissionUtils.isNotificationListenerEnabled(context)) {
                    requestRebind(ComponentName(context.applicationContext, SMSNotificationListener::class.java))
                    Log.i(TAG, "Requested NotificationListenerService rebind.")
                }
            } catch (e: Exception) {
                Log.w(TAG, "requestRebind skipped: ${e.message}")
            }
        }
    }

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    private val duplicateDetector = DuplicateDetector(
        deduplicationWindowMs = 60_000L,
        maxEventsPerMinute = 15
    )

    private lateinit var preferencesRepository: UserPreferencesRepository
    private lateinit var database: AppDatabase
    private lateinit var connectionManager: BackendConnectionManager
    private lateinit var scanRepository: ScanRepository

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = UserPreferencesRepository(applicationContext)
        database = AppDatabase.getDatabase(applicationContext)
        connectionManager = BackendConnectionManager.getInstance(applicationContext)
        scanRepository = ScanRepository(applicationContext, database, preferencesRepository, connectionManager)
        Log.i(TAG, "SMS Shield Notification Listener service created.")
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        _listenerConnectedFlow.value = true
        Log.i(TAG, "SMS Shield Notification Listener connected successfully.")
        connectionManager.triggerImmediateCheck(reason = "listener_connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
        _listenerConnectedFlow.value = false
        Log.w(TAG, "SMS Shield Notification Listener disconnected; requesting OS rebind.")
        requestRebindIfPermitted(applicationContext)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        // If OS delivered a notification while static flag lagged, mark connected
        if (!isConnected) {
            isConnected = true
            _listenerConnectedFlow.value = true
        }

        val packageName = sbn.packageName
        val isSms = SupportedSmsApps.isSupported(packageName)
        val isPayment = SupportedPaymentApps.isSupported(packageName)

        // 1. Whitelist Check: strictly reject unapproved packages at listener boundary
        if (!isSms && !isPayment) {
            return
        }

        serviceScope.launch {
            try {
                // 2. Monitoring Preference Check
                val prefs = preferencesRepository.userPreferencesFlow.first()
                if (!prefs.isMonitoringEnabled) {
                    Log.d(TAG, "Monitoring disabled in user preferences; ignoring $packageName.")
                    return@launch
                }

                if (isSms && !prefs.smsMonitoringEnabled) {
                    Log.d(TAG, "SMS notification monitoring disabled; ignoring $packageName.")
                    return@launch
                }

                if (isPayment && !prefs.isPaymentAppMonitoringEnabled) {
                    Log.d(TAG, "Payment/Banking notification monitoring disabled; ignoring $packageName.")
                    return@launch
                }

                // 3. Defensive Content Parsing
                when (val parseResult = NotificationParser.parse(sbn, allowPaymentApps = prefs.isPaymentAppMonitoringEnabled)) {
                    is NotificationParseResult.Success -> {
                        processIncomingSms(parseResult.parsed, prefs.securityAlertsEnabled)
                    }
                    is NotificationParseResult.PaymentCollectRequest -> {
                        processPaymentCollectRequest(parseResult.parsed, parseResult.collectInfo, prefs.securityAlertsEnabled)
                    }
                    is NotificationParseResult.BypassedBenignOtp -> {
                        Log.d(TAG, "Benign transactional OTP safely bypassed.")
                    }
                    is NotificationParseResult.RedactedOrEmpty -> {
                        Log.d(TAG, "Notification from $packageName contained no readable text or was redacted.")
                    }
                    is NotificationParseResult.IgnoredUnsupportedPackage -> {
                        // Ignored
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling incoming notification: ${e.message}", e)
            }
        }
    }

    private suspend fun processPaymentCollectRequest(
        parsed: ParsedSmsNotification,
        collectInfo: CollectRequestInfo,
        alertsEnabled: Boolean
    ) {
        Log.i(TAG, "Processing payment collect request from ${parsed.packageName} (amount=${collectInfo.requestedAmount})")
        val checkResult = duplicateDetector.checkAndRecord(
            packageName = parsed.packageName,
            sender = parsed.sender,
            messageText = parsed.messageText,
            currentTimeMs = parsed.timestamp
        )

        if (checkResult !is IngestionCheckResult.Accepted) {
            return
        }

        val scanResult = scanRepository.scanMessage(
            messageText = parsed.messageText,
            sourceType = "payment_notification",
            sourcePackage = parsed.packageName
        )

        scanResult.onSuccess { scanItem ->
            Log.i(TAG, "Processed payment notification: classification=${scanItem.classification.name}, source=${scanItem.analysisSource}")
            val alertPayload = AlertDecisionEngine.evaluate(scanItem)
            if (alertsEnabled && (alertPayload.shouldAlert || (scanItem.riskScore ?: 0.0) >= 70.0)) {
                AlertNotificationManager.showSecurityAlert(applicationContext, scanItem)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed to scan payment notification: ${err.message}")
        }
    }

    private suspend fun processIncomingSms(
        parsed: ParsedSmsNotification,
        alertsEnabled: Boolean
    ) {
        val checkResult = duplicateDetector.checkAndRecord(
            packageName = parsed.packageName,
            sender = parsed.sender,
            messageText = parsed.messageText,
            currentTimeMs = parsed.timestamp
        )

        when (checkResult) {
            is IngestionCheckResult.Duplicate -> {
                Log.d(TAG, "Suppressed duplicate notification from ${parsed.packageName}")
                return
            }
            is IngestionCheckResult.RateLimited -> {
                Log.w(TAG, "Notification ingestion throttled (${checkResult.maxPerMinute}/min).")
                return
            }
            is IngestionCheckResult.Accepted -> {
                // Proceed
            }
        }

        val scanResult = scanRepository.scanMessage(
            messageText = parsed.messageText,
            sourceType = "notification_auto",
            sourcePackage = parsed.packageName
        )

        scanResult.onSuccess { scanItem ->
            Log.i(TAG, "Processed notification scan: ${scanItem.classification.name}, source=${scanItem.analysisSource}, score=${scanItem.riskScore}")
            val alertPayload = AlertDecisionEngine.evaluate(scanItem)
            if (alertsEnabled && alertPayload.shouldAlert) {
                AlertNotificationManager.showSecurityAlert(applicationContext, scanItem)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed to analyze notification: ${err.message}")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isConnected = false
        _listenerConnectedFlow.value = false
        serviceJob.cancel()
        Log.i(TAG, "SMS Shield Notification Listener destroyed.")
    }
}
