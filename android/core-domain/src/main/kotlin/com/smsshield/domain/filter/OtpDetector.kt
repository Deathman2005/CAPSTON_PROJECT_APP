package com.smsshield.domain.filter

import java.util.regex.Pattern

/**
 * Result classification of the OTP privacy check and secret scrubbing helper.
 */
sealed class OtpCheckResult {
    /** Pure transactional OTP message with no URLs or threats. Safe to bypass. */
    object BenignOtpOnly : OtpCheckResult()

    /** OTP mentioned alongside suspicious threats or phishing links. Requires active threat analysis. */
    data class SuspiciousOtpDemand(val reason: String) : OtpCheckResult()

    /** Standard message not centered on OTP authentication. */
    object NotOtpOnly : OtpCheckResult()
}

/**
 * Defensive OTP detection, privacy filtering, and local secret redaction.
 *
 * Protects user privacy by:
 * 1. Identifying authentic, benign OTP notifications and bypassing ingestion.
 * 2. Detecting credential-solicitation / threat OTP lures so scammers cannot hide behind OTP words.
 * 3. Redacting numeric OTP/PIN secrets before transmitting suspicious messages for cloud ML inspection.
 */
object OtpDetector {

    private val OTP_CODE_REGEX = Pattern.compile(
        """(?i)\b(\d{4,8})\b"""
    )

    private val SENSITIVE_SECRET_REGEX = Pattern.compile(
        """(?i)\b(?:otp|pin|passcode|cvv|code|mpin)\s*(?:is|:|-|=)?\s*(\d{4,8})\b|\b(\d{4,8})\s*(?:is your|as)\s*(?:otp|pin|verification code|passcode|mpin)\b"""
    )

    private val OTP_KEYWORDS = listOf(
        "otp", "one time password", "verification code", "security code",
        "auth code", "login code", "passcode"
    )

    private val THREAT_KEYWORDS = listOf(
        "blocked", "suspended", "deactivated", "urgent", "kyc", "pan", "fine", "penalty",
        "share otp", "send otp", "tell otp", "provide otp", "enter pin", "verify pin",
        "cashback", "refund", "lottery", "prize", "collect request", "upi://"
    )

    /**
     * Inspects message text and extracted URLs to determine if it is an authentic OTP-only message.
     */
    fun evaluate(messageText: String?, urlCount: Int): OtpCheckResult {
        if (messageText.isNullOrBlank()) return OtpCheckResult.NotOtpOnly

        val lower = messageText.lowercase()
        val hasOtpKeyword = OTP_KEYWORDS.any { lower.contains(it) }
        val hasNumericCode = OTP_CODE_REGEX.matcher(messageText).find()

        if (!hasOtpKeyword && !hasNumericCode) {
            return OtpCheckResult.NotOtpOnly
        }

        if (urlCount > 0) {
            return OtpCheckResult.SuspiciousOtpDemand("Message contains both verification codes and external web links")
        }

        val matchedThreat = THREAT_KEYWORDS.firstOrNull { lower.contains(it) }
        if (matchedThreat != null) {
            return OtpCheckResult.SuspiciousOtpDemand("Message combines verification codes with urgent or deceptive trigger: '$matchedThreat'")
        }

        if (hasOtpKeyword && hasNumericCode) {
            return OtpCheckResult.BenignOtpOnly
        }

        return OtpCheckResult.NotOtpOnly
    }

    /**
     * Redacts sensitive numeric OTPs, PINs, or CVVs before cloud inspection or deferred storage
     * while preserving scam phrasing context for ML classification.
     */
    fun redactSensitiveSecrets(text: String): String {
        val matcher = SENSITIVE_SECRET_REGEX.matcher(text)
        val sb = StringBuffer()
        while (matcher.find()) {
            val fullMatch = matcher.group(0)
            val code = matcher.group(1) ?: matcher.group(2)
            val replaced = if (code != null) fullMatch.replace(code, "[REDACTED_SECRET]") else "[REDACTED_SECRET]"
            matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(replaced))
        }
        matcher.appendTail(sb)
        return sb.toString()
    }
}
