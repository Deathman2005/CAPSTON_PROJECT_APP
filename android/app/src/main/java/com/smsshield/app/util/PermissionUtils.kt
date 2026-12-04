package com.smsshield.app.util

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.smsshield.app.service.SMSNotificationListener

object PermissionUtils {

    /**
     * Checks if the app currently possesses the NotificationListener permission.
     * Uses multiple fallback strategies for maximum reliability across OEM Android ROMs.
     */
    fun isNotificationListenerEnabled(context: Context): Boolean {
        try {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            if (enabledPackages.contains(context.packageName)) {
                return true
            }
        } catch (_: Exception) { }

        return try {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            flat != null && flat.contains(context.packageName)
        } catch (_: Exception) {
            SMSNotificationListener.isConnected
        }
    }

    /**
     * Checks if Android 13+ POST_NOTIFICATIONS runtime permission is granted.
     */
    fun arePostNotificationsGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * Checks if Android Doze / Battery Optimization exemption is granted for this app.
     */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Checks if Android 9+ Background Restriction is active (app restricted from running in background).
     */
    fun isBackgroundRestricted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                am?.isBackgroundRestricted ?: false
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    }

    /**
     * Returns an intent to navigate the user directly to the Android Notification Access settings screen.
     */
    fun createNotificationListenerSettingsIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    fun isXiaomiDevice(): Boolean {
        val man = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        return man.contains("xiaomi") || man.contains("redmi") || man.contains("poco") ||
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")
    }

    fun getManufacturerGuidance(): String {
        val man = Build.MANUFACTURER.orEmpty().lowercase()
        return when {
            isXiaomiDevice() ->
                "Xiaomi / HyperOS / MIUI: Enable Autostart and set Battery Saver to 'No restrictions' in App Info."
            man.contains("samsung") ->
                "Samsung OneUI: Exclude SMS Shield from Sleeping Apps under Settings -> Battery -> Background usage limits."
            man.contains("oppo") || man.contains("realme") || man.contains("oneplus") ->
                "Oppo / Realme / OnePlus: Enable Auto-Launch and Allow Background Activity in App Battery Usage."
            man.contains("vivo") || man.contains("iqoo") ->
                "Vivo / iQOO: Allow High Background Power Consumption and Autostart in iManager / App Info."
            else ->
                "Set Battery usage to 'Unrestricted' in App Info so Android does not pause notification delivery."
        }
    }

    fun openXiaomiAutostart(context: Context): Boolean {
        val intents = listOf(
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
        )
        for (intent in intents) {
            try {
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(intent)
                return true
            } catch (_: Exception) { }
        }
        return false
    }

    fun requestIgnoreBatteryOptimizations(context: Context): Boolean {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isIgnoringBatteryOptimizations(context.packageName)) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                return true
            }
        } catch (_: Exception) { }

        return openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
