package com.smsshield.app

import com.smsshield.app.data.local.ScanRecordDao
import com.smsshield.app.data.local.ScanRecordEntity
import com.smsshield.app.ui.viewmodel.ClassificationFilter
import com.smsshield.app.ui.viewmodel.HistoryViewModel
import com.smsshield.domain.model.SecurityClassification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeDao: FakeScanRecordDao
    private lateinit var viewModel: HistoryViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakeScanRecordDao()
        viewModel = HistoryViewModel(fakeDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialEmptyState() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect { } }
        testScheduler.advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(0, state.totalCount)
        assertEquals(0, state.filteredScans.size)
        assertEquals(ClassificationFilter.ALL, state.selectedFilter)
        assertEquals("", state.searchQuery)
        job.cancel()
    }

    @Test
    fun testPopulatedScansAndCounts() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect { } }
        fakeDao.records.value = sampleEntities()
        testScheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(3, state.totalCount)
        assertEquals(1, state.maliciousCount)
        assertEquals(1, state.suspiciousCount)
        assertEquals(1, state.safeCount)
        assertEquals(3, state.filteredScans.size)
        job.cancel()
    }

    @Test
    fun testSearchQueryFiltering() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect { } }
        fakeDao.records.value = sampleEntities()
        testScheduler.advanceUntilIdle()

        viewModel.setSearchQuery("electricity")
        testScheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.filteredScans.size)
        assertEquals(SecurityClassification.MALICIOUS, state.filteredScans.first().classification)
        assertTrue(state.filteredScans.first().detectionReasons.first().contains("electricity", ignoreCase = true))
        job.cancel()
    }

    @Test
    fun testClassificationFilter() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect { } }
        fakeDao.records.value = sampleEntities()
        testScheduler.advanceUntilIdle()

        viewModel.setFilter(ClassificationFilter.SAFE)
        testScheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.filteredScans.size)
        assertEquals(SecurityClassification.SAFE, state.filteredScans.first().classification)
        job.cancel()
    }

    @Test
    fun testDeleteSingleScan() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect { } }
        fakeDao.records.value = sampleEntities()
        testScheduler.advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.totalCount)

        viewModel.deleteScan("scan-1")
        testScheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(2, state.totalCount)
        assertTrue(state.allScans.none { it.id == "scan-1" })
        job.cancel()
    }

    @Test
    fun testClearAllHistory() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect { } }
        fakeDao.records.value = sampleEntities()
        testScheduler.advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.totalCount)

        viewModel.clearAllHistory()
        testScheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(0, state.totalCount)
        assertEquals(0, state.filteredScans.size)
        job.cancel()
    }

    private fun sampleEntities(): List<ScanRecordEntity> {
        return listOf(
            ScanRecordEntity(
                id = "scan-1",
                timestamp = 1730000000000L,
                classification = "MALICIOUS",
                riskScore = 95.0,
                confidence = 0.98,
                urlCount = 1,
                extractedUrlsString = "http://fake-power.top",
                detectionReasonsString = "Electricity disconnection scam threat",
                recommendation = "Do not call the unverified phone number.",
                sourceCategory = "sms_notification"
            ),
            ScanRecordEntity(
                id = "scan-2",
                timestamp = 1730001000000L,
                classification = "SUSPICIOUS",
                riskScore = 65.0,
                confidence = 0.85,
                urlCount = 0,
                extractedUrlsString = "",
                detectionReasonsString = "Unverified collect request reward lure",
                recommendation = "Verify payee identity.",
                sourceCategory = "payment_notification"
            ),
            ScanRecordEntity(
                id = "scan-3",
                timestamp = 1730002000000L,
                classification = "SAFE",
                riskScore = 5.0,
                confidence = 0.99,
                urlCount = 0,
                extractedUrlsString = "",
                detectionReasonsString = "",
                recommendation = "Legitimate banking transaction.",
                sourceCategory = "sms_notification"
            )
        )
    }

    class FakeScanRecordDao : ScanRecordDao {
        val records = MutableStateFlow<List<ScanRecordEntity>>(emptyList())

        override fun getAllScans(): Flow<List<ScanRecordEntity>> = records
        override fun getRecentScans(limit: Int): Flow<List<ScanRecordEntity>> = records.map { it.take(limit) }
        override fun getTotalScanCount(): Flow<Int> = records.map { it.size }
        override fun getScanCountByClassification(classification: String): Flow<Int> =
            records.map { list -> list.count { it.classification.equals(classification, ignoreCase = true) } }

        override suspend fun getScanById(id: String): ScanRecordEntity? =
            records.value.firstOrNull { it.id == id }

        override suspend fun insertScan(scan: ScanRecordEntity) {
            records.value = listOf(scan) + records.value.filter { it.id != scan.id }
        }

        override suspend fun deleteScan(id: String) {
            records.value = records.value.filter { it.id != id }
        }

        override suspend fun deleteScansOlderThan(cutoffTimestampMs: Long): Int {
            val before = records.value.size
            records.value = records.value.filter { it.timestamp >= cutoffTimestampMs }
            return before - records.value.size
        }

        override suspend fun clearAllScans() {
            records.value = emptyList()
        }
    }
}
