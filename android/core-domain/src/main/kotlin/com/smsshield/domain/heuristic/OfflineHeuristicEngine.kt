package com.smsshield.domain.heuristic

import com.smsshield.domain.model.SecurityClassification
import com.smsshield.domain.parser.UrlExtractor
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

/**
 * Result produced by the offline heuristic engine.
 */
data class OfflineAssessmentResult(
    val classification: SecurityClassification,
    val riskScore: Double,
    val confidence: Double,
    val reasons: List<String>,
    val recommendation: String,
    val detectedFraudType: String? = null,
    val extractedVpas: List<String> = emptyList(),
    val extractedUrls: List<String> = emptyList()
)

/**
 * Domain-expert offline heuristic engine for Android client and core-domain.
 *
 * Provides immediate, zero-latency local analysis whenever cloud backend verification is
 * unavailable. Clearly distinguishes offline assessment from cloud ML + Threat Intel analysis.
 */
object OfflineHeuristicEngine {

    private val EMAIL_DOMAINS = setOf(
        "gmail.com", "yahoo.com", "outlook.com", "hotmail.com", "icloud.com",
        "rediffmail.com", "protonmail.com", "mail.com", "zoho.com"
    )

    private val CANDIDATE_HANDLE_REGEX = Pattern.compile(
        """\b([a-zA-Z0-9.\-_]{2,256}@[a-zA-Z0-9.\-_]{2,64})\b"""
    )

    private val PHONE_REGEX = Pattern.compile(
        """\b(?:\+91[-.\s]?)?[6-9]\d{9}\b"""
    )

    private val UPI_LINK_REGEX = Pattern.compile(
        """(?i)(upi://[^\s"'<>]+)"""
    )

    /**
     * Extracts standalone UPI Virtual Payment Addresses (VPAs), strictly excluding common emails.
     */
    fun extractVpaAddresses(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val matcher = CANDIDATE_HANDLE_REGEX.matcher(text)
        val vpas = mutableListOf<String>()
        while (matcher.find()) {
            val candidate = matcher.group(1).trim().lowercase()
            val domain = candidate.substringAfter("@")
            val isEmail = domain.contains(".") || EMAIL_DOMAINS.contains(domain)
            if (!isEmail) {
                vpas.add(candidate)
            }
        }
        return vpas.distinct()
    }

    /**
     * Analyzes incoming SMS or notification text completely offline.
     */
    fun evaluateSms(text: String, preExtractedUrls: List<String>? = null): OfflineAssessmentResult {
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            return OfflineAssessmentResult(
                classification = SecurityClassification.SAFE,
                riskScore = 0.0,
                confidence = 0.99,
                reasons = listOf("[Local Offline] Empty text payload"),
                recommendation = "Local offline analysis: No content to inspect."
            )
        }

        val lower = trimmed.lowercase()
        val urls = preExtractedUrls ?: UrlExtractor.extractUrls(trimmed)
        val vpas = extractVpaAddresses(trimmed)
        val hasPhoneNumber = PHONE_REGEX.matcher(trimmed).find()

        val reasons = mutableListOf<String>()
        var riskScore = 10.0
        var detectedType: String? = null

        // Scenario 1: Electricity / Utility Disconnection Scam
        val isElectricity = (lower.contains("electricity") || lower.contains("power") || lower.contains("bijli") || lower.contains("urja") || lower.contains("bses") || lower.contains("bill unpaid"))
        val isDisconnection = (lower.contains("disconnect") || lower.contains("cut") || lower.contains("unpaid") || lower.contains("due to unpaid") || lower.contains("9:30 pm") || lower.contains("tonight"))
        if (isElectricity && isDisconnection) {
            riskScore = maxOf(riskScore, 96.0)
            detectedType = "electricity_scam"
            reasons.add("[Offline Warning] Electricity Disconnection Threat: Scammers spoof utility alerts threatening immediate power shutoff to force panic payments or rogue APK installs.")
        }

        // Scenario 2: Bank KYC / Account Suspension Phishing
        val isBankLure = lower.contains("sbi") || lower.contains("hdfc") || lower.contains("icici") || lower.contains("pnb") || lower.contains("axis") || lower.contains("bank") || lower.contains("netbanking")
        val isKycUrgent = lower.contains("kyc") || lower.contains("pan card") || lower.contains("pan") || lower.contains("aadhaar") || lower.contains("blocked") || lower.contains("suspended") || lower.contains("deactivated")
        if (isKycUrgent && urls.isNotEmpty()) {
            riskScore = maxOf(riskScore, 95.0)
            detectedType = "kyc_phishing"
            reasons.add("[Offline Warning] Urgent KYC Suspension Threat: Legitimate banks NEVER demand credential updates or PAN linking via embedded SMS links.")
        } else if (isBankLure && isKycUrgent) {
            riskScore = maxOf(riskScore, 85.0)
            detectedType = "kyc_phishing"
            reasons.add("[Offline Warning] Account Block Threat: Message threatens account deactivation. Contact your official bank branch directly.")
        }

        // Scenario 3: UPI Collect / Reward / Cashback / Refund Lure
        val isReward = lower.contains("won") || lower.contains("cashback") || lower.contains("reward") || lower.contains("lottery") || lower.contains("kbc") || lower.contains("prize") || lower.contains("credited rs")
        val isRefundLure = lower.contains("refund") || lower.contains("reimburse") || lower.contains("reversed")
        val isCollect = lower.contains("collect") || lower.contains("pin") || lower.contains("approve") || lower.contains("claim") || lower.contains("accept")
        if (isReward && (isCollect || vpas.isNotEmpty() || urls.isNotEmpty())) {
            riskScore = maxOf(riskScore, 94.0)
            detectedType = "cashback_upi_scam"
            reasons.add("[Offline Warning] Fraudulent Reward/Cashback Lure: Approving a UPI collect request or entering a PIN ALWAYS DEBITS money, never credits it.")
        } else if (isRefundLure && (isCollect || vpas.isNotEmpty() || urls.isNotEmpty())) {
            riskScore = maxOf(riskScore, 91.0)
            detectedType = detectedType ?: "refund_fraud"
            reasons.add("[Offline Warning] Fake Refund / Reversal Trap: Authentic refunds never require approving a payment collect request or entering your UPI PIN.")
        }

        // Scenario 4: Credential Harvest (Demanding OTP, PIN, CVV)
        val isOtpDemand = (lower.contains("share otp") || lower.contains("send otp") || lower.contains("provide otp") || lower.contains("enter pin") || lower.contains("verify pin") || lower.contains("mpin") || lower.contains("cvv") || lower.contains("card details"))
        if (isOtpDemand) {
            riskScore = maxOf(riskScore, 92.0)
            detectedType = detectedType ?: "credential_harvest"
            reasons.add("[Offline Warning] Sensitive Credential Solicitation: Demands verification codes or banking PIN. Bank employees never ask for OTPs or PINs.")
        }

        // Scenario 5: Fake Customer Support / Screen-Sharing Trojan Lure
        val isSupportLure = lower.contains("customer care") || lower.contains("helpline") || lower.contains("support executive") || lower.contains("toll free")
        val hasScreenShareApp = lower.contains("anydesk") || lower.contains("teamviewer") || lower.contains("quicksupport") || lower.contains("rustdesk") || lower.contains("screen share")
        if (hasScreenShareApp || (isSupportLure && (hasPhoneNumber || urls.isNotEmpty()))) {
            riskScore = maxOf(riskScore, 90.0)
            detectedType = detectedType ?: "fake_customer_support"
            reasons.add("[Offline Warning] Fake Customer Support / Remote Access Risk: Never call unverified SMS helpline numbers or install screen-sharing apps for bank/UPI support.")
        }

        // Scenario 6: Work from Home / Part-time Job Scams
        val isJob = (lower.contains("work from home") || lower.contains("earn daily") || lower.contains("part time job") || lower.contains("daily income") || lower.contains("earn ₹") || lower.contains("earn rs"))
        val isSocialApp = lower.contains("telegram") || lower.contains("whatsapp")
        if (isJob && (isSocialApp || urls.isNotEmpty())) {
            riskScore = maxOf(riskScore, 88.0)
            detectedType = "job_scam"
            reasons.add("[Offline Warning] High-Return Job Scam: Unsolicited offers promising exorbitant daily pay for simple tasks are advance-fee fraud schemes.")
        }

        // Scenario 7: Malicious APK Distribution
        if (urls.any { it.endsWith(".apk", ignoreCase = true) } || lower.contains(".apk") || lower.contains("install app")) {
            riskScore = maxOf(riskScore, 95.0)
            detectedType = "malicious_apk"
            reasons.add("[Offline Warning] Sideloaded APK Download Link: Installing APK files from SMS links bypasses Google Play Protect and can install banking Trojans.")
        }

        // Scenario 8: Embedded UPI Payment Deep Link (`upi://pay?...`)
        val upiMatcher = UPI_LINK_REGEX.matcher(trimmed)
        if (upiMatcher.find()) {
            val embeddedUpiResult = evaluateUpiIntent(upiMatcher.group(1))
            riskScore = maxOf(riskScore, embeddedUpiResult.riskScore)
            if (detectedType == null && embeddedUpiResult.detectedFraudType != null) {
                detectedType = embeddedUpiResult.detectedFraudType
            }
            reasons.addAll(embeddedUpiResult.reasons)
            if (embeddedUpiResult.riskScore < 60.0) {
                riskScore = maxOf(riskScore, 65.0)
                reasons.add("[Offline Note] Contains direct UPI payment intent link — verify payee before proceeding.")
            }
        }

        // Scenario 9: External Unverified URLs (Shorteners, Punycode, generic external links)
        if (urls.isNotEmpty()) {
            val shorteners = listOf("bit.ly", "tinyurl", "t.co", "rb.gy", "cutt.ly", "is.gd", "shorturl", "xn--")
            val hasObfuscatedUrl = urls.any { u -> shorteners.any { u.contains(it, ignoreCase = true) } }
            if (hasObfuscatedUrl && riskScore < 75.0) {
                riskScore = maxOf(riskScore, 75.0)
                reasons.add("[Offline Warning] Obfuscated/Shortened URL (${urls.first()}) hides true destination and could not be cloud-verified offline.")
            } else if (riskScore < 65.0) {
                riskScore = maxOf(riskScore, 65.0)
                reasons.add("[Offline Note] Contains unverified external link (${urls.first()}). Cloud verification unavailable while offline.")
            }
        }

        // Scenario 10: Standalone VPA Handle
        if (vpas.isNotEmpty()) {
            reasons.add("Identified payment handle: ${vpas.first()}")
            if (riskScore < 50.0) {
                riskScore = maxOf(riskScore, 20.0)
            }
        }

        // Classification and Recommendation Synthesis
        val classification = when {
            riskScore >= 85.0 -> SecurityClassification.MALICIOUS
            riskScore >= 60.0 -> SecurityClassification.SUSPICIOUS
            else -> SecurityClassification.SAFE
        }

        val recommendation = when (classification) {
            SecurityClassification.MALICIOUS -> "HIGH-RISK FRAUD (Local Offline Analysis): Do not click links, call unknown numbers, or enter your UPI PIN."
            SecurityClassification.SUSPICIOUS -> "SUSPICIOUS MESSAGE (Local Offline Analysis): Cloud verification unavailable. Exercise extreme caution before clicking links or paying."
            SecurityClassification.SAFE -> "Local offline analysis: No known offline scam patterns triggered (cloud verification unavailable — stay alert for unexpected requests)."
            SecurityClassification.UNKNOWN -> "Local offline analysis indeterminate."
        }

        return OfflineAssessmentResult(
            classification = classification,
            riskScore = riskScore,
            confidence = if (urls.isNotEmpty() && classification == SecurityClassification.SAFE) 0.65 else 0.85,
            reasons = reasons,
            recommendation = recommendation,
            detectedFraudType = detectedType,
            extractedVpas = vpas,
            extractedUrls = urls
        )
    }

    /**
     * Evaluates a raw UPI Payment URI (e.g. `upi://pay?pa=...`) completely offline.
     */
    fun evaluateUpiIntent(upiUri: String): OfflineAssessmentResult {
        val trimmed = upiUri.trim()
        if (!trimmed.startsWith("upi://", ignoreCase = true)) {
            return OfflineAssessmentResult(
                classification = SecurityClassification.UNKNOWN,
                riskScore = 50.0,
                confidence = 0.60,
                reasons = listOf("[Local Offline] Not a valid UPI URI scheme"),
                recommendation = "Local offline analysis: Provide a standard upi://pay URI."
            )
        }

        val params = parseUpiQueryParams(trimmed)
        val pa = params["pa"].orEmpty().lowercase()
        val pn = params["pn"].orEmpty()
        val amStr = params["am"]
        val tn = params["tn"].orEmpty().lowercase()
        val mode = params["mode"].orEmpty()

        val reasons = mutableListOf<String>()
        var riskScore = 15.0
        var detectedType: String? = null

        val amount = amStr?.toDoubleOrNull()

        // Rule 1: Collect Request Disguised as Credit/Refund
        val isCollectMode = mode == "05" || tn.contains("collect")
        val hasCreditLure = tn.contains("refund") || tn.contains("cashback") || tn.contains("prize") || tn.contains("won") || tn.contains("bonus") || tn.contains("reward") || tn.contains("claim")

        if (isCollectMode || hasCreditLure) {
            riskScore = 96.0
            detectedType = "upi_collect_fraud"
            reasons.add("CRITICAL FRAUD ALERT: Collect request with credit/refund promise ('$tn'). Scanning QR or approving this request DEBITS ₹${amount ?: 0.0} from your bank account.")
        }

        // Rule 2: Reverse Token Drain Micro-Payment Probe
        if (amount != null && amount == 1.0 && (tn.contains("verify") || tn.contains("token") || tn.contains("approve"))) {
            riskScore = maxOf(riskScore, 78.0)
            detectedType = "micro_payment_probe"
            reasons.add("Micro-Payment Token Probe: ₹1.00 mandate request used by fraudsters to validate active accounts for subsequent high-value debits.")
        }

        // Rule 3: Institutional Name Impersonation
        val isInstitutionalName = pn.contains("sbi", ignoreCase = true) || pn.contains("hdfc", ignoreCase = true) || pn.contains("electricity", ignoreCase = true) || pn.contains("support", ignoreCase = true) || pn.contains("care", ignoreCase = true)
        val isPersonalVpa = pa.endsWith("@paytm") || pa.endsWith("@ybl") || pa.endsWith("@apl") || pa.endsWith("@ibl") || pa.contains("phonepe")
        if (isInstitutionalName && isPersonalVpa) {
            riskScore = maxOf(riskScore, 86.0)
            detectedType = "payee_impersonation"
            reasons.add("Payee Impersonation: Merchant title ('$pn') uses an official brand name, but routes to a personal wallet handle ('$pa').")
        }

        val classification = when {
            riskScore >= 85.0 -> SecurityClassification.MALICIOUS
            riskScore >= 60.0 -> SecurityClassification.SUSPICIOUS
            else -> SecurityClassification.SAFE
        }

        val recommendation = when (classification) {
            SecurityClassification.MALICIOUS -> "DO NOT ENTER YOUR UPI PIN! (Local Offline Analysis): Entering your PIN will send money to $pa."
            SecurityClassification.SUSPICIOUS -> "Local Offline Analysis: Verify payee identity ($pa) carefully before authorizing."
            SecurityClassification.SAFE -> "Local Offline Analysis: Standard UPI payment intent. Verify amount ₹${amount ?: 0.0} before paying."
            SecurityClassification.UNKNOWN -> "Verify details before proceeding."
        }

        return OfflineAssessmentResult(
            classification = classification,
            riskScore = riskScore,
            confidence = 0.88,
            reasons = reasons,
            recommendation = recommendation,
            detectedFraudType = detectedType,
            extractedVpas = if (pa.isNotBlank()) listOf(pa) else emptyList()
        )
    }

    private fun parseUpiQueryParams(uriString: String): Map<String, String> {
        val query = uriString.substringAfter("?", "")
        if (query.isBlank()) return emptyMap()

        val params = mutableMapOf<String, String>()
        for (pair in query.split("&")) {
            val parts = pair.split("=", limit = 2)
            if (parts.size == 2) {
                val key = parts[0].trim().lowercase()
                val value = try {
                    URLDecoder.decode(parts[1], StandardCharsets.UTF_8.name())
                } catch (e: Exception) {
                    parts[1]
                }
                params[key] = value
            }
        }
        return params
    }
}
