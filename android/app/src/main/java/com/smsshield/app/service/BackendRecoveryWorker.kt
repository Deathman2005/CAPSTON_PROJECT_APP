package com.smsshield.app.service

import android.content.Context
import android.util.Log
import androidx.work.*
import com.smsshield.app.data.local.AppDatabase
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.remote.BackendConnectionManager
import com.smsshield.app.data.repository.ScanRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Battery-efficient, network-constrained WorkManager worker for background backend recovery,
 * retention cleanup, listener rebind verification, and optional deferred scan synchronization.
 */
class BackendRecoveryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "BackendRecoveryWorker"
        private const val PERIODIC_WORK_NAME = "sms_shield_periodic_recovery"
        private const val EXPEDITED_WORK_NAME = "sms_shield_expedited_recovery"

        fun schedulePeriodicRecovery(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(false)
                .build()

            val request = PeriodicWorkRequestBuilder<BackendRecoveryWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
            Log.d(TAG, "Scheduled network-constrained periodic recovery worker.")
        }

        fun cancelPeriodicRecovery(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_WORK_NAME)
            Log.d(TAG, "Cancelled periodic recovery worker because monitoring is disabled.")
        }

        fun enqueueExpeditedRecovery(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<BackendRecoveryWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                EXPEDITED_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
            Log.d(TAG, "Enqueued network-constrained one-time backend recovery work.")
        }
    }

    override suspend fun doWork(): Result {
        return try {
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val prefs = prefsRepo.userPreferencesFlow.first()
            val database = AppDatabase.getDatabase(applicationContext)
            val connectionManager = BackendConnectionManager.getInstance(applicationContext)
            val scanRepository = ScanRepository(applicationContext, database, prefsRepo, connectionManager)

            // Enforce local scan history retention & expire stale deferred items
            val purged = scanRepository.purgeExpiredRecords(prefs.dataRetentionDays)
            if (purged > 0) {
                Log.i(TAG, "Purged $purged expired scan records (> ${prefs.dataRetentionDays}d).")
            }

            // Re-request listener bind if permission is granted but listener disconnected
            if (prefs.isMonitoringEnabled && !SMSNotificationListener.isConnected) {
                SMSNotificationListener.requestRebindIfPermitted(applicationContext)
            }

            if (!prefs.autoReconnectEnabled) {
                return Result.success()
            }

            val healthy = connectionManager.checkHealthSuspend(reason = "workmanager_recovery", force = true)
            if (healthy) {
                val synced = scanRepository.syncDeferredScans()
                if (synced > 0) {
                    Log.i(TAG, "Synchronized $synced deferred scan(s) with Cloud AI.")
                }
                Result.success()
            } else {
                Result.retry()
            }
        } catch (e: Exception) {
            Log.w(TAG, "BackendRecoveryWorker encountered error: ${e.message}")
            Result.retry()
        }
    }
}
