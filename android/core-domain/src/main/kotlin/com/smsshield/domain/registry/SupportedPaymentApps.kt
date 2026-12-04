package com.smsshield.domain.registry

import java.util.regex.Pattern

/**
 * Metadata descriptor for an approved UPI payment or banking application.
 */
data class PaymentAppInfo(
    val packageName: String,
    val displayName: String,
    val vendor: String,
    val isDefaultSupported: Boolean = true
)

/**
 * Deconstructed payment collect request information parsed from notifications.
 */
data class CollectRequestInfo(
    val requester: String?,
    val requestedAmount: Double?,
    val rawText: String,
    val isCollectRequest: Boolean = true
)

/**
 * Extensible registry and parser for approved UPI payment and banking applications.
 *
 * Responsibilities:
 * 1. Whitelists verified Indian UPI payment apps (Google Pay, PhonePe, Paytm, BHIM, CRED)
 *    and major Indian banking apps (SBI YONO, HDFC MobileBanking, ICICI iMobile, Axis Mobile).
 * 2. Parses and flags deceptive collect request push notifications ("XYZ requested Rs 2,000").
 * 3. Only inspects content exposed through user-authorized Android notifications.
 */
object SupportedPaymentApps {

    const val PACKAGE_GOOGLE_PAY = "com.google.android.apps.nbu.paisa.user"
    const val PACKAGE_PHONEPE = "com.phonepe.app"
    const val PACKAGE_PAYTM = "net.one97.paytm"
    const val PACKAGE_BHIM = "in.org.npci.upiapp"
    const val PACKAGE_CRED = "com.dreamplug.androidapp"
    const val PACKAGE_SBI_YONO = "com.sbi.lotusintouch"
    const val PACKAGE_HDFC_BANK = "com.snapwork.hdfc"
    const val PACKAGE_ICICI_IMOBILE = "com.csam.icici.bank.imobile"
    const val PACKAGE_AXIS_MOBILE = "com.axis.mobile"

    private val APPROVED_APPS = listOf(
        PaymentAppInfo(
            packageName = PACKAGE_GOOGLE_PAY,
            displayName = "Google Pay",
            vendor = "Google LLC"
        ),
        PaymentAppInfo(
            packageName = PACKAGE_PHONEPE,
            displayName = "PhonePe",
            vendor = "PhonePe Private Limited"
        ),
        PaymentAppInfo(
            packageName = PACKAGE_PAYTM,
            displayName = "Paytm",
            vendor = "One97 Communications"
        ),
        PaymentAppInfo(
            packageName = PACKAGE_BHIM,
            displayName = "BHIM UPI",
            vendor = "NPCI"
        ),
        PaymentAppInfo(
            packageName = PACKAGE_CRED,
            displayName = "CRED",
            vendor = "Dreamplug Technologies"
        ),
        PaymentAppInfo(
            packageName = PACKAGE_SBI_YONO,
            displayName = "YONO SBI",
            vendor = "State Bank of India"
        ),
        PaymentAppInfo(
            packageName = PACKAGE_HDFC_BANK,
            displayName = "HDFC Bank MobileBanking",
            vendor = "HDFC Bank"
        ),
        PaymentAppInfo(
            packageName = PACKAGE_ICICI_IMOBILE,
            displayName = "iMobile Pay",
            vendor = "ICICI Bank"
        ),
        PaymentAppInfo(
            packageName = PACKAGE_AXIS_MOBILE,
            displayName = "Axis Mobile",
            vendor = "Axis Bank"
        )
    )

    private val APPROVED_PACKAGE_SET = APPROVED_APPS.map { it.packageName.lowercase() }.toSet()

    // Regex to match collect requests: "X requested ₹500", "Collect request of Rs 1,000", "Payment request from Y"
    private val COLLECT_REQUEST_PATTERN = Pattern.compile(
        """(?i)\b(?:requested|request(?:ing)?\s+(?:to\s+pay|for)?|collect\s+request|payment\s+request|approve\s+(?:to\s+pay|request))\b"""
    )

    // Regex to extract amount in currency format
    private val AMOUNT_PATTERN = Pattern.compile(
        """(?i)(?:rs\.?|inr|₹)\s*([0-9]+(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?)"""
    )

    /**
     * Checks whether the specified package name belongs to a verified UPI payment or banking app.
     */
    fun isSupported(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return APPROVED_PACKAGE_SET.contains(packageName.trim().lowercase())
    }

    /**
     * Retrieves application metadata for a supported package, or null if unsupported.
     */
    fun getAppInfo(packageName: String?): PaymentAppInfo? {
        if (packageName.isNullOrBlank()) return null
        return APPROVED_APPS.firstOrNull { it.packageName.equals(packageName.trim(), ignoreCase = true) }
    }

    /**
     * Returns an unmodifiable list of all currently supported payment & banking applications.
     */
    fun getAllSupported(): List<PaymentAppInfo> = APPROVED_APPS

    /**
     * Identifies whether the notification text represents a UPI collect/debit request.
     */
    fun isCollectRequestNotification(title: String?, text: String?): Boolean {
        val combined = "${title.orEmpty()} ${text.orEmpty()}".trim()
        if (combined.isBlank()) return false
        return COLLECT_REQUEST_PATTERN.matcher(combined).find()
    }

    /**
     * Parses collect request notification details including requested amount and requester name.
     */
    fun extractCollectRequestDetails(title: String?, text: String?): CollectRequestInfo? {
        val combined = "${title.orEmpty()} ${text.orEmpty()}".trim()
        if (!isCollectRequestNotification(title, text)) return null

        val amountMatcher = AMOUNT_PATTERN.matcher(combined)
        val amount = if (amountMatcher.find()) {
            amountMatcher.group(1)?.replace(",", "")?.toDoubleOrNull()
        } else {
            null
        }

        val requester = title?.trim()?.takeIf { it.isNotBlank() }

        return CollectRequestInfo(
            requester = requester,
            requestedAmount = amount,
            rawText = combined,
            isCollectRequest = true
        )
    }
}
