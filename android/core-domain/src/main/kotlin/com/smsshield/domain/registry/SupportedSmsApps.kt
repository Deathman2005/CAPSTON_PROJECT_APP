package com.smsshield.domain.registry

/**
 * Metadata descriptor for an approved SMS application.
 */
data class SmsAppInfo(
    val packageName: String,
    val displayName: String,
    val vendor: String,
    val isDefaultSupported: Boolean = true
)

/**
 * Extensible registry of approved SMS messaging applications.
 *
 * NON-NEGOTIABLE SAFETY CONSTRAINT:
 * Only notifications originating from verified SMS applications in this registry
 * (plus user-authorized apps in [SupportedPaymentApps]) are ever parsed. Notifications
 * from third-party social messengers (WhatsApp, Telegram, Signal) or email clients
 * are strictly rejected at the listener boundary.
 */
object SupportedSmsApps {

    const val PACKAGE_GOOGLE_MESSAGES = "com.google.android.apps.messaging"
    const val PACKAGE_SAMSUNG_MESSAGES = "com.samsung.android.messaging"
    const val PACKAGE_XIAOMI_MESSAGES = "com.android.mms"
    const val PACKAGE_AOSP_MESSAGING = "com.android.messaging"
    const val PACKAGE_ONEPLUS_MESSAGES = "com.oneplus.mms"
    const val PACKAGE_OPPO_MESSAGES = "com.coloros.mms"
    const val PACKAGE_OPLUS_MESSAGES = "com.oplus.mms"
    const val PACKAGE_VIVO_MESSAGES = "com.vivo.message"
    const val PACKAGE_MOTOROLA_MESSAGES = "com.motorola.messaging"

    private val APPROVED_APPS = listOf(
        SmsAppInfo(
            packageName = PACKAGE_GOOGLE_MESSAGES,
            displayName = "Google Messages",
            vendor = "Google LLC"
        ),
        SmsAppInfo(
            packageName = PACKAGE_SAMSUNG_MESSAGES,
            displayName = "Samsung Messages",
            vendor = "Samsung Electronics"
        ),
        SmsAppInfo(
            packageName = PACKAGE_XIAOMI_MESSAGES,
            displayName = "Xiaomi / System Messages",
            vendor = "Xiaomi / AOSP"
        ),
        SmsAppInfo(
            packageName = PACKAGE_AOSP_MESSAGING,
            displayName = "AOSP / Stock Messaging",
            vendor = "Android Open Source Project"
        ),
        SmsAppInfo(
            packageName = PACKAGE_ONEPLUS_MESSAGES,
            displayName = "OnePlus Messages",
            vendor = "OnePlus"
        ),
        SmsAppInfo(
            packageName = PACKAGE_OPPO_MESSAGES,
            displayName = "Oppo / Realme Messages",
            vendor = "Oppo / ColorOS"
        ),
        SmsAppInfo(
            packageName = PACKAGE_OPLUS_MESSAGES,
            displayName = "Oplus / Realme Messages",
            vendor = "Oplus"
        ),
        SmsAppInfo(
            packageName = PACKAGE_VIVO_MESSAGES,
            displayName = "Vivo Messages",
            vendor = "Vivo Mobile"
        ),
        SmsAppInfo(
            packageName = PACKAGE_MOTOROLA_MESSAGES,
            displayName = "Motorola Messages",
            vendor = "Motorola Mobility"
        )
    )

    private val APPROVED_PACKAGE_SET = APPROVED_APPS.map { it.packageName.lowercase() }.toSet()

    /**
     * Checks whether the specified package name belongs to a verified, supported SMS application.
     */
    fun isSupported(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return APPROVED_PACKAGE_SET.contains(packageName.trim().lowercase())
    }

    /**
     * Retrieves application metadata for a supported package, or null if unsupported.
     */
    fun getAppInfo(packageName: String?): SmsAppInfo? {
        if (packageName.isNullOrBlank()) return null
        return APPROVED_APPS.firstOrNull { it.packageName.equals(packageName.trim(), ignoreCase = true) }
    }

    /**
     * Returns an unmodifiable list of all currently supported SMS applications.
     */
    fun getAllSupported(): List<SmsAppInfo> = APPROVED_APPS
}
