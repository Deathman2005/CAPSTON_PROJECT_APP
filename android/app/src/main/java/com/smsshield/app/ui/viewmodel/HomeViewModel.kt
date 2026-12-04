package com.smsshield.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.smsshield.app.data.local.ScanRecordDao
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.remote.BackendConnectionManager
import com.smsshield.app.data.repository.ScanRepository
import com.smsshield.app.service.SMSNotificationListener
import com.smsshield.domain.model.BackendConnectionSnapshot
import com.smsshield.domain.model.BackendConnectionState
import com.smsshield.domain.model.ScanItem
import com.smsshield.domain.model.UserPreferences
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class ProtectionState {
    FULL_PROTECTION,
    OFFLINE_PROTECTION,
    RECONNECTING,
    SERVER_WAKING_UP,
    PROTECTION_DISABLED
}

data class HomeUiState(
    val protectionState: ProtectionState = ProtectionState.PROTECTION_DISABLED,
    val connectionState: BackendConnectionState = BackendConnectionState.CONNECTING,
    val isMonitoringEnabled: Boolean = false,
    val isListenerPermissionGranted: Boolean = false,
    val isListenerServiceBound: Boolean = false,
    val isBackendReachable: Boolean? = null,
    val isCheckingHealth: Boolean = false,
    val autoReconnectEnabled: Boolean = true,
    val offlineFallbackEnabled: Boolean = true,
    val lastConnectedAtMs: Long? = null,
    val lastScanAtMs: Long? = null,
    val nextRetryAtMs: Long? = null,
    val retryAttempt: Int = 0,
    val backendErrorMessage: String? = null,
    val activeBackendUrl: String = UserPreferencesRepository.DEFAULT_BACKEND_URL,
    val totalScans: Int = 0,
    val safeCount: Int = 0,
    val suspiciousCount: Int = 0,
    val maliciousCount: Int = 0,
    val recentScans: List<ScanItem> = emptyList()
)

class HomeViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val scanRecordDao: ScanRecordDao,
    private val scanRepository: ScanRepository? = null,
    private val connectionManager: BackendConnectionManager? = null,
    connectionStateFlowOverride: StateFlow<BackendConnectionSnapshot>? = null,
    listenerBoundFlow: StateFlow<Boolean> = SMSNotificationListener.listenerConnectedFlow
) : ViewModel() {

    private val _isPermissionGranted = MutableStateFlow(false)
    private val _manualChecking = MutableStateFlow(false)

    private val fallbackConnectionFlow = MutableStateFlow(BackendConnectionSnapshot())
    private val activeConnectionFlow: StateFlow<BackendConnectionSnapshot> =
        connectionStateFlowOverride ?: connectionManager?.connectionState ?: fallbackConnectionFlow

    private val _countsFlow = combine(
        scanRecordDao.getTotalScanCount().catch { emit(0) },
        scanRecordDao.getScanCountByClassification("SAFE").catch { emit(0) },
        scanRecordDao.getScanCountByClassification("SUSPICIOUS").catch { emit(0) },
        scanRecordDao.getScanCountByClassification("MALICIOUS").catch { emit(0) }
    ) { total, safe, suspicious, malicious ->
        listOf(total, safe, suspicious, malicious)
    }

    private val _statusTupleFlow = combine(
        preferencesRepository.userPreferencesFlow,
        _isPermissionGranted,
        listenerBoundFlow,
        activeConnectionFlow,
        _manualChecking
    ) { prefs, permGranted, listenerBound, connSnapshot, manualChecking ->
        StatusTuple(prefs, permGranted, listenerBound, connSnapshot, manualChecking)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        _statusTupleFlow,
        _countsFlow,
        scanRecordDao.getRecentScans(10).catch { emit(emptyList()) }
    ) { status, counts, recent ->
        val prefs = status.prefs
        val permGranted = status.permGranted
        val conn = status.connSnapshot
        val listenerBound = status.listenerBound || SMSNotificationListener.isConnected

        val protection = when {
            !permGranted || !prefs.isMonitoringEnabled -> ProtectionState.PROTECTION_DISABLED
            conn.state == BackendConnectionState.CONNECTED -> ProtectionState.FULL_PROTECTION
            conn.state == BackendConnectionState.SERVER_WAKING_UP -> ProtectionState.SERVER_WAKING_UP
            conn.state == BackendConnectionState.CONNECTING ||
                conn.state == BackendConnectionState.RECONNECTING ||
                conn.state == BackendConnectionState.RATE_LIMITED -> ProtectionState.RECONNECTING
            else -> ProtectionState.OFFLINE_PROTECTION
        }

        val reachable: Boolean? = when (conn.state) {
            BackendConnectionState.CONNECTED -> true
            BackendConnectionState.CONNECTING -> null
            else -> false
        }

        val lastScan = recent.maxOfOrNull { it.timestamp } ?: prefs.lastSuccessfulScanAtMs

        HomeUiState(
            protectionState = protection,
            connectionState = conn.state,
            isMonitoringEnabled = prefs.isMonitoringEnabled,
            isListenerPermissionGranted = permGranted,
            isListenerServiceBound = listenerBound,
            isBackendReachable = reachable,
            isCheckingHealth = status.manualChecking || conn.state == BackendConnectionState.CONNECTING,
            autoReconnectEnabled = prefs.autoReconnectEnabled,
            offlineFallbackEnabled = prefs.offlineFallbackEnabled,
            lastConnectedAtMs = conn.lastConnectedAtMs ?: prefs.lastSuccessfulBackendSyncAtMs,
            lastScanAtMs = lastScan,
            nextRetryAtMs = conn.nextRetryAtMs,
            retryAttempt = conn.retryAttempt,
            backendErrorMessage = conn.lastErrorMessage,
            activeBackendUrl = conn.activeBackendUrl.ifBlank { prefs.backendUrl },
            totalScans = counts[0],
            safeCount = counts[1],
            suspiciousCount = counts[2],
            maliciousCount = counts[3],
            recentScans = recent.map { it.toDomain() }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun updatePermissionStatus(isGranted: Boolean) {
        _isPermissionGranted.value = isGranted
    }

    /**
     * Triggers an immediate backend health check via [BackendConnectionManager] (or fallback repo).
     * Used automatically on resume and optionally as a troubleshooting button.
     */
    fun checkBackendHealth() {
        viewModelScope.launch {
            _manualChecking.value = true
            try {
                if (connectionManager != null) {
                    connectionManager.checkHealthSuspend(reason = "ui_check", force = true)
                } else {
                    scanRepository?.checkBackendHealth()
                }
            } finally {
                _manualChecking.value = false
            }
        }
    }

    private data class StatusTuple(
        val prefs: UserPreferences,
        val permGranted: Boolean,
        val listenerBound: Boolean,
        val connSnapshot: BackendConnectionSnapshot,
        val manualChecking: Boolean
    )
}
