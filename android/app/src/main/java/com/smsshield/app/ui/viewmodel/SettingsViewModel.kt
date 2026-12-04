package com.smsshield.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.smsshield.app.data.local.AppDatabase
import com.smsshield.app.data.local.ScanRecordDao
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.remote.BackendConnectionManager
import com.smsshield.domain.model.UserPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val scanRecordDao: ScanRecordDao,
    private val connectionManager: BackendConnectionManager? = null,
    private val database: AppDatabase? = null
) : ViewModel() {

    val userPreferences: StateFlow<UserPreferences> = preferencesRepository.userPreferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserPreferences()
        )

    fun toggleMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setMonitoringEnabled(enabled)
        }
    }

    fun toggleAutoReconnect(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoReconnectEnabled(enabled)
            if (enabled) {
                connectionManager?.resetAndCheckNow("auto_reconnect_enabled")
            }
        }
    }

    fun toggleOfflineFallback(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setOfflineFallbackEnabled(enabled)
        }
    }

    fun toggleSmsMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSmsMonitoringEnabled(enabled)
        }
    }

    fun togglePaymentAppMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPaymentAppMonitoringEnabled(enabled)
        }
    }

    fun toggleSecurityAlerts(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSecurityAlertsEnabled(enabled)
        }
    }

    fun toggleDeferredCloudAnalysis(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDeferredCloudAnalysisEnabled(enabled)
            if (!enabled) {
                try {
                    database?.deferredScanDao()?.clearAll()
                } catch (_: Exception) { }
            }
        }
    }

    fun updateBackendUrl(url: String) {
        viewModelScope.launch {
            preferencesRepository.setBackendUrl(url)
            connectionManager?.resetAndCheckNow("url_updated")
        }
    }

    fun resetBackendUrlToDefault() {
        updateBackendUrl(UserPreferencesRepository.DEFAULT_BACKEND_URL)
    }

    fun updateDataRetention(days: Int) {
        viewModelScope.launch {
            preferencesRepository.setDataRetentionDays(days)
        }
    }

    fun clearAllHistory(onCleared: () -> Unit = {}) {
        viewModelScope.launch {
            scanRecordDao.clearAllScans()
            try {
                database?.deferredScanDao()?.clearAll()
            } catch (_: Exception) { }
            onCleared()
        }
    }
}
