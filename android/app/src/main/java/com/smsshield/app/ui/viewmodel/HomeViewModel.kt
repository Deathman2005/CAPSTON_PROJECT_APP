package com.smsshield.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.smsshield.app.data.local.ScanRecordDao
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.repository.ScanRepository
import com.smsshield.domain.model.ScanItem
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class ProtectionState {
    FULLY_PROTECTED,
    LIMITED_PROTECTION,
    PERMISSION_REQUIRED,
    BACKEND_UNAVAILABLE,
    MONITORING_PAUSED
}

data class HomeUiState(
    val protectionState: ProtectionState = ProtectionState.LIMITED_PROTECTION,
    val isMonitoringEnabled: Boolean = false,
    val isListenerPermissionGranted: Boolean = false,
    val isBackendReachable: Boolean? = null,
    val isCheckingHealth: Boolean = false,
    val totalScans: Int = 0,
    val safeCount: Int = 0,
    val suspiciousCount: Int = 0,
    val maliciousCount: Int = 0,
    val recentScans: List<ScanItem> = emptyList()
)

class HomeViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val scanRecordDao: ScanRecordDao,
    private val scanRepository: ScanRepository? = null
) : ViewModel() {

    private val _isPermissionGranted = MutableStateFlow(false)
    private val _backendReachable = MutableStateFlow<Boolean?>(null)
    private val _isCheckingHealth = MutableStateFlow(false)

    private val _countsFlow = combine(
        scanRecordDao.getTotalScanCount().catch { emit(0) },
        scanRecordDao.getScanCountByClassification("SAFE").catch { emit(0) },
        scanRecordDao.getScanCountByClassification("SUSPICIOUS").catch { emit(0) },
        scanRecordDao.getScanCountByClassification("MALICIOUS").catch { emit(0) }
    ) { total, safe, suspicious, malicious ->
        listOf(total, safe, suspicious, malicious)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        preferencesRepository.userPreferencesFlow,
        _isPermissionGranted,
        _backendReachable,
        _isCheckingHealth,
        _countsFlow,
        scanRecordDao.getRecentScans(10).catch { emit(emptyList()) }
    ) { flows ->
        val prefs = flows[0] as com.smsshield.domain.model.UserPreferences
        val permGranted = flows[1] as Boolean
        val backendReachable = flows[2] as Boolean?
        val checkingHealth = flows[3] as Boolean
        @Suppress("UNCHECKED_CAST")
        val counts = flows[4] as List<Int>
        @Suppress("UNCHECKED_CAST")
        val recent = flows[5] as List<com.smsshield.app.data.local.ScanRecordEntity>

        val protection = when {
            !permGranted -> ProtectionState.PERMISSION_REQUIRED
            !prefs.isMonitoringEnabled -> ProtectionState.MONITORING_PAUSED
            backendReachable == false -> ProtectionState.BACKEND_UNAVAILABLE
            backendReachable == true -> ProtectionState.FULLY_PROTECTED
            else -> ProtectionState.LIMITED_PROTECTION
        }

        HomeUiState(
            protectionState = protection,
            isMonitoringEnabled = prefs.isMonitoringEnabled,
            isListenerPermissionGranted = permGranted,
            isBackendReachable = backendReachable,
            isCheckingHealth = checkingHealth,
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

    fun checkBackendHealth() {
        if (scanRepository == null) return
        viewModelScope.launch {
            _isCheckingHealth.value = true
            try {
                val isHealthy = scanRepository.checkBackendHealth()
                _backendReachable.value = isHealthy
            } catch (e: Exception) {
                _backendReachable.value = false
            } finally {
                _isCheckingHealth.value = false
            }
        }
    }
}

