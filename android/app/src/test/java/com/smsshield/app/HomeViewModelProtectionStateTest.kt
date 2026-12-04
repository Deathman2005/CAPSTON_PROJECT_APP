package com.smsshield.app

import com.smsshield.app.data.local.ScanRecordDao
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.repository.ScanRepository
import com.smsshield.app.ui.viewmodel.HomeViewModel
import com.smsshield.app.ui.viewmodel.ProtectionState
import com.smsshield.domain.model.BackendConnectionSnapshot
import com.smsshield.domain.model.BackendConnectionState
import com.smsshield.domain.model.UserPreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelProtectionStateTest {

    private val testDispatcher = StandardTestDispatcher()
    private val prefsRepo = mockk<UserPreferencesRepository>()
    private val scanDao = mockk<ScanRecordDao>()
    private val scanRepo = mockk<ScanRepository>()

    private val userPrefsFlow = MutableStateFlow(UserPreferences(isMonitoringEnabled = false))
    private val connFlow = MutableStateFlow(BackendConnectionSnapshot())
    private val listenerFlow = MutableStateFlow(false)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        every { prefsRepo.userPreferencesFlow } returns userPrefsFlow
        every { scanDao.getTotalScanCount() } returns flowOf(0)
        every { scanDao.getScanCountByClassification(any()) } returns flowOf(0)
        every { scanDao.getRecentScans(any()) } returns flowOf(emptyList())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testProtectionDisabledWhenPermissionRevoked() = runTest(testDispatcher) {
        userPrefsFlow.value = UserPreferences(isMonitoringEnabled = true)
        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo, null, connFlow, listenerFlow)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(false)
        testScheduler.advanceUntilIdle()

        assertEquals(ProtectionState.PROTECTION_DISABLED, viewModel.uiState.value.protectionState)
        job.cancel()
    }

    @Test
    fun testProtectionDisabledWhenMonitoringPaused() = runTest(testDispatcher) {
        userPrefsFlow.value = UserPreferences(isMonitoringEnabled = false)
        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo, null, connFlow, listenerFlow)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(true)
        testScheduler.advanceUntilIdle()

        assertEquals(ProtectionState.PROTECTION_DISABLED, viewModel.uiState.value.protectionState)
        job.cancel()
    }

    @Test
    fun testServerWakingUpState() = runTest(testDispatcher) {
        userPrefsFlow.value = UserPreferences(isMonitoringEnabled = true)
        connFlow.value = BackendConnectionSnapshot(state = BackendConnectionState.SERVER_WAKING_UP)

        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo, null, connFlow, listenerFlow)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(true)
        testScheduler.advanceUntilIdle()

        assertEquals(ProtectionState.SERVER_WAKING_UP, viewModel.uiState.value.protectionState)
        job.cancel()
    }

    @Test
    fun testOfflineProtectionAndAutomaticRecoveryToFullProtection() = runTest(testDispatcher) {
        userPrefsFlow.value = UserPreferences(isMonitoringEnabled = true)
        connFlow.value = BackendConnectionSnapshot(state = BackendConnectionState.OFFLINE, isNetworkAvailable = false)

        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo, null, connFlow, listenerFlow)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(true)
        testScheduler.advanceUntilIdle()

        assertEquals(ProtectionState.OFFLINE_PROTECTION, viewModel.uiState.value.protectionState)
        assertEquals(false, viewModel.uiState.value.isBackendReachable)

        // Simulate automatic background reconnection transitioning to RECONNECTING -> CONNECTED
        connFlow.value = BackendConnectionSnapshot(state = BackendConnectionState.RECONNECTING, retryAttempt = 1)
        testScheduler.advanceUntilIdle()
        assertEquals(ProtectionState.RECONNECTING, viewModel.uiState.value.protectionState)

        connFlow.value = BackendConnectionSnapshot(
            state = BackendConnectionState.CONNECTED,
            lastConnectedAtMs = 1796000000000L
        )
        testScheduler.advanceUntilIdle()
        assertEquals(ProtectionState.FULL_PROTECTION, viewModel.uiState.value.protectionState)
        assertEquals(true, viewModel.uiState.value.isBackendReachable)
        job.cancel()
    }
}
