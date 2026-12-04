package com.smsshield.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.smsshield.app.MainActivity
import com.smsshield.domain.alert.AlertDecisionEngine
import com.smsshield.domain.alert.AlertPriority
import com.smsshield.domain.model.ScanItem
import java.util.Collections

/**
 * Handles creation and dispatch of real-time security warning notifications.
 *
 * Security & Privacy guarantees:
 * 1. Lockscreen visibility is set to VISIBILITY_PRIVATE so sensitive details are redacted on locked devices.
 * 2. Deduplicates recent alert dispatches by scanId.
 * 3. Displays risk score, detection source, short explanation, and tap-to-inspect action.
 * 4. Never automatically opens suspicious URLs or payment URIs.
 */
object AlertNotificationManager {

    private const val TAG = "AlertNotificationManager"
    const val CHANNEL_ID = "SMS_SHIELD_SECURITY_ALERTS"
    const val STATUS_CHANNEL_ID = "SMS_SHIELD_PROTECTION_STATUS"
    private const val CHANNEL_NAME = "Security Scam Alerts"
    private const val CHANNEL_DESCRIPTION = "High-priority alerts when phishing, scams, UPI fraud, or malicious URLs are detected"
    private const val STATUS_CHANNEL_NAME = "Protection Status"
    private const val STATUS_CHANNEL_DESCRIPTION = "Low-priority operational notices if background protection requires attention"

    private val recentlyAlertedIds = Collections.synchronizedSet(linkedSetOf<String>())

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val alertChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESCRIPTION
                enableVibration(true)
                setShowBadge(true)
                // Redact sensitive content on lock screen while still showing alert presence
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }

            val statusChannel = NotificationChannel(
                STATUS_CHANNEL_ID,
                STATUS_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = STATUS_CHANNEL_DESCRIPTION
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }

            manager.createNotificationChannel(alertChannel)
            manager.createNotificationChannel(statusChannel)
            Log.d(TAG, "Notification channels registered.")
        }
    }

    fun showSecurityAlert(context: Context, scan: ScanItem, notifyIfSafe: Boolean = false) {
        createNotificationChannel(context)

        if (!notifyIfSafe && recentlyAlertedIds.contains(scan.id)) {
            Log.d(TAG, "Duplicate security alert suppressed for scanId=${scan.id}")
            return
        }

        val payload = AlertDecisionEngine.evaluate(scan)

        val title: String
        val body: String
        val priority: Int
        val sourceBadge: String = payload.detectionSourceLabel

        if (payload.shouldAlert) {
            title = payload.title
            body = payload.body
            priority = when (payload.priority) {
                AlertPriority.HIGH -> NotificationCompat.PRIORITY_HIGH
                AlertPriority.DEFAULT -> NotificationCompat.PRIORITY_DEFAULT
                AlertPriority.NONE -> NotificationCompat.PRIORITY_LOW
            }
        } else if (notifyIfSafe) {
            title = "✅ SMS Shield: Message Safe ($sourceBadge)"
            body = "No scam patterns or malicious URLs detected."
            priority = NotificationCompat.PRIORITY_DEFAULT
        } else {
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("EXTRA_SCAN_ID", scan.id)
            putExtra("EXTRA_CLASSIFICATION", scan.classification.name)
            putExtra("EXTRA_RISK_SCORE", scan.riskScore ?: 0.0)
            putExtra("EXTRA_ANALYSIS_SOURCE", sourceBadge)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            scan.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("SMS Shield Security Alert")
            .setContentText("Suspicious activity detected ($sourceBadge). Unlock phone to review safely.")
            .build()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(sourceBadge)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$body\n\nRecommended Action: ${scan.recommendation}")
            )
            .setPriority(priority)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_menu_view,
                "View Full Analysis",
                pendingIntent
            )
            .setAutoCancel(true)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        try {
            manager?.notify(scan.id.hashCode(), builder.build())
            synchronized(recentlyAlertedIds) {
                recentlyAlertedIds.add(scan.id)
                if (recentlyAlertedIds.size > 100) {
                    recentlyAlertedIds.iterator().let { it.next(); it.remove() }
                }
            }
            Log.i(TAG, "Dispatched security alert for scanId=${scan.id} [$sourceBadge]")
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to post notification: POST_NOTIFICATIONS permission not granted ($e)")
        }
    }
}
