package com.smsshield.domain.model

/**
 * User privacy, continuous protection, and monitoring preferences contract.
 * NON-NEGOTIABLE RULE: Notification monitoring is opt-in by default;
 * automatic backend reconnection and offline fallback protect users reliably.
 */
data class UserPreferences(
    val isMonitoringEnabled: Boolean = false,
    val isPaymentAppMonitoringEnabled: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val backendUrl: String = "https://capston-project-app.onrender.com",
    val dataRetentionDays: Int = 30,
    val autoReconnectEnabled: Boolean = true,
    val offlineFallbackEnabled: Boolean = true,
    val smsMonitoringEnabled: Boolean = true,
    val securityAlertsEnabled: Boolean = true,
    val deferredCloudAnalysisEnabled: Boolean = false,
    val lastSuccessfulScanAtMs: Long? = null,
    val lastSuccessfulBackendSyncAtMs: Long? = null
)
