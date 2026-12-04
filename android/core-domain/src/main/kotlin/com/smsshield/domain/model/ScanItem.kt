package com.smsshield.domain.model

/**
 * Domain representation of an analyzed SMS or URL scan.
 * STRICT PRIVACY REQUIREMENT: Raw message text is NEVER stored in persistent history.
 */
data class ScanItem(
    val id: String,
    val timestamp: Long,
    val classification: SecurityClassification,
    val riskScore: Double?,
    val confidence: Double,
    val urlCount: Int,
    val extractedUrls: List<String>,
    val detectionReasons: List<String>,
    val recommendation: String,
    val sourceCategory: String,
    val explanation: ExplanationApiModel? = null,
    val upiDetails: UpiIntentApiModel? = null,
    val payloadType: String? = null,
    val scannedText: String? = null,
    val analysisSource: AnalysisSource = AnalysisSource.LOCAL_OFFLINE,
    val isVerifiedByCloud: Boolean = false
)
