package com.smsshield.domain.alert

import com.smsshield.domain.filter.OtpDetector
import com.smsshield.domain.model.AnalysisSource
import com.smsshield.domain.model.ScanItem
import com.smsshield.domain.model.SecurityClassification

enum class AlertPriority {
    HIGH,
    DEFAULT,
    NONE
}

data class AlertNotificationPayload(
    val shouldAlert: Boolean,
    val priority: AlertPriority,
    val title: String,
    val body: String,
    val riskScore: Double?,
    val scanId: String,
    val recommendation: String,
    val detectionSourceLabel: String = "Local Offline"
)

object AlertDecisionEngine {

    /**
     * Determines whether an incoming scan result warrants an intrusive user notification.
     * Enforces privacy by ensuring raw financial content and verification codes are never
     * exposed on the lock screen or notification banner.
     */
    fun evaluate(scan: ScanItem): AlertNotificationPayload {
        val sourceLabel = when (scan.analysisSource) {
            AnalysisSource.CLOUD_AI -> "Cloud AI"
            AnalysisSource.CLOUD_PENDING -> "Local Offline (Cloud Sync Pending)"
            AnalysisSource.LOCAL_OFFLINE -> "Local Offline"
        }

        return when (scan.classification) {
            SecurityClassification.MALICIOUS -> {
                val scoreDisplay = scan.riskScore?.let { "Risk ${it.toInt()}/100 • $sourceLabel: " } ?: "$sourceLabel: "
                val customTitle = scan.explanation?.summary_title?.takeIf { it.isNotBlank() }?.let { "⚠️ Dangerous Scam: $it" }
                    ?: "⚠️ Dangerous Scam Detected"
                val rawReason = scan.explanation?.why_flagged?.takeIf { it.isNotBlank() }
                    ?: scan.detectionReasons.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: "High-risk phishing or payment fraud indicators detected. Do not click links or enter your PIN."
                val safeReason = OtpDetector.redactSensitiveSecrets(rawReason)

                AlertNotificationPayload(
                    shouldAlert = true,
                    priority = AlertPriority.HIGH,
                    title = customTitle,
                    body = "$scoreDisplay$safeReason",
                    riskScore = scan.riskScore,
                    scanId = scan.id,
                    recommendation = scan.recommendation,
                    detectionSourceLabel = sourceLabel
                )
            }
            SecurityClassification.SUSPICIOUS -> {
                val scoreDisplay = scan.riskScore?.let { "Risk ${it.toInt()}/100 • $sourceLabel: " } ?: "$sourceLabel: "
                val customTitle = scan.explanation?.summary_title?.takeIf { it.isNotBlank() }?.let { "⚡ Suspicious Message: $it" }
                    ?: "⚡ Suspicious Message Alert"
                val rawReason = scan.explanation?.why_flagged?.takeIf { it.isNotBlank() }
                    ?: scan.detectionReasons.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: "Message exhibits suspicious indicators. Verify independently before acting."
                val safeReason = OtpDetector.redactSensitiveSecrets(rawReason)

                AlertNotificationPayload(
                    shouldAlert = true,
                    priority = AlertPriority.DEFAULT,
                    title = customTitle,
                    body = "$scoreDisplay$safeReason",
                    riskScore = scan.riskScore,
                    scanId = scan.id,
                    recommendation = scan.recommendation,
                    detectionSourceLabel = sourceLabel
                )
            }
            SecurityClassification.SAFE, SecurityClassification.UNKNOWN -> {
                AlertNotificationPayload(
                    shouldAlert = false,
                    priority = AlertPriority.NONE,
                    title = "",
                    body = "",
                    riskScore = scan.riskScore,
                    scanId = scan.id,
                    recommendation = scan.recommendation,
                    detectionSourceLabel = sourceLabel
                )
            }
        }
    }
}
