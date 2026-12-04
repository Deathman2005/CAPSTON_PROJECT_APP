package com.smsshield.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.smsshield.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restores NotificationListener binding and WorkManager recovery schedules after
 * device reboot, rapid boot, or application update.
 */
class MonitoringRecoveryReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MonitoringRecoveryRcv"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i(TAG, "Received recovery broadcast: $action")

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlertNotificationManager.createNotificationChannel(appContext)
                val prefsRepo = UserPreferencesRepository(appContext)
                prefsRepo.migrateLegacyBackendUrlIfNeeded()
                val prefs = prefsRepo.userPreferencesFlow.first()

                if (prefs.isMonitoringEnabled) {
                    SMSNotificationListener.requestRebindIfPermitted(appContext)
                    BackendRecoveryWorker.schedulePeriodicRecovery(appContext)
                    if (prefs.autoReconnectEnabled) {
                        BackendRecoveryWorker.enqueueExpeditedRecovery(appContext)
                    }
                    Log.i(TAG, "Restored continuous monitoring schedules after $action.")
                } else {
                    Log.d(TAG, "Monitoring disabled in preferences; skipping boot schedule.")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error during recovery receiver execution: ${e.message}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
