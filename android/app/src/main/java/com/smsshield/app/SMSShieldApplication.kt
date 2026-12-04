package com.smsshield.app

import android.app.Application
import com.smsshield.app.data.local.AppDatabase
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.remote.BackendConnectionManager
import com.smsshield.app.data.repository.ScanRepository
import com.smsshield.app.service.AlertNotificationManager
import com.smsshield.app.service.BackendRecoveryWorker
import com.smsshield.app.service.SMSNotificationListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SMSShieldApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var preferencesRepository: UserPreferencesRepository
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var connectionManager: BackendConnectionManager
        private set
    lateinit var scanRepository: ScanRepository
        private set

    override fun onCreate() {
        super.onCreate()

        AlertNotificationManager.createNotificationChannel(this)

        preferencesRepository = UserPreferencesRepository(applicationContext)
        database = AppDatabase.getDatabase(applicationContext)
        connectionManager = BackendConnectionManager.getInstance(applicationContext)
        scanRepository = ScanRepository(applicationContext, database, preferencesRepository, connectionManager)

        connectionManager.initialize()

        // React to monitoring enable/disable to schedule or cancel background recovery work
        appScope.launch {
            preferencesRepository.userPreferencesFlow
                .map { it.isMonitoringEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (enabled) {
                        BackendRecoveryWorker.schedulePeriodicRecovery(applicationContext)
                        SMSNotificationListener.requestRebindIfPermitted(applicationContext)
                    } else {
                        BackendRecoveryWorker.cancelPeriodicRecovery(applicationContext)
                    }
                }
        }

        // Automatically process deferred scans whenever backend connection recovers
        appScope.launch {
            connectionManager.reconnectedEvents.collect {
                try {
                    scanRepository.syncDeferredScans()
                } catch (_: Exception) { }
            }
        }
    }
}
