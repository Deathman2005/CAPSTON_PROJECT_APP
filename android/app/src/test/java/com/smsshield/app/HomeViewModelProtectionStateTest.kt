package com.smsshield.app

import com.smsshield.app.data.local.ScanRecordDao
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.app.data.repository.ScanRepository
import com.smsshield.app.ui.viewmodel.HomeViewModel
import com.smsshield.app.ui.viewmodel.ProtectionState
import com.smsshield.domain.model.UserPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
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
    fun testPermissionRequiredState() = runTest(testDispatcher) {
        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(false)
        testScheduler.advanceUntilIdle()

        assertEquals(ProtectionState.PERMISSION_REQUIRED, viewModel.uiState.value.protectionState)
        job.cancel()
    }

    @Test
    fun testMonitoringPausedState() = runTest(testDispatcher) {
        userPrefsFlow.value = UserPreferences(isMonitoringEnabled = false)
        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(true)
        testScheduler.advanceUntilIdle()

        assertEquals(ProtectionState.MONITORING_PAUSED, viewModel.uiState.value.protectionState)
        job.cancel()
    }

    @Test
    fun testLimitedProtectionInitialState() = runTest(testDispatcher) {
        userPrefsFlow.value = UserPreferences(isMonitoringEnabled = true)
        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(true)
        testScheduler.advanceUntilIdle()

        // Prior to explicit health check, defaults to LIMITED_PROTECTION (offline engine ready)
        assertEquals(ProtectionState.LIMITED_PROTECTION, viewModel.uiState.value.protectionState)
        job.cancel()
    }

    @Test
    fun testFullyProtectedStateWhenBackendHealthy() = runTest(testDispatcher) {
        userPrefsFlow.value = UserPreferences(isMonitoringEnabled = true)
        coEvery { scanRepo.checkBackendHealth() } returns true

        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(true)
        viewModel.checkBackendHealth()
        testScheduler.advanceUntilIdle()

        assertEquals(ProtectionState.FULLY_PROTECTED, viewModel.uiState.value.protectionState)
        assertEquals(true, viewModel.uiState.value.isBackendReachable)
        job.cancel()
    }

    @Test
    fun testBackendUnavailableStateWhenBackendFails() = runTest(testDispatcher) {
        userPrefsFlow.value = UserPreferences(isMonitoringEnabled = true)
        coEvery { scanRepo.checkBackendHealth() } returns false

        val viewModel = HomeViewModel(prefsRepo, scanDao, scanRepo)
        val job = launch { viewModel.uiState.collect { } }
        viewModel.updatePermissionStatus(true)
        viewModel.checkBackendHealth()
        testScheduler.advanceUntilIdle()

        assertEquals(ProtectionState.BACKEND_UNAVAILABLE, viewModel.uiState.value.protectionState)
        assertEquals(false, viewModel.uiState.value.isBackendReachable)
        job.cancel()
    }
}
