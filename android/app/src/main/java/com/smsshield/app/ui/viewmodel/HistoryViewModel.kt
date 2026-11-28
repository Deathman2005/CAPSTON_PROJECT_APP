package com.smsshield.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.smsshield.app.data.local.ScanRecordDao
import com.smsshield.domain.model.ScanItem
import com.smsshield.domain.model.SecurityClassification
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class ClassificationFilter {
    ALL,
    MALICIOUS,
    SUSPICIOUS,
    SAFE
}

data class HistoryUiState(
    val searchQuery: String = "",
    val selectedFilter: ClassificationFilter = ClassificationFilter.ALL,
    val allScans: List<ScanItem> = emptyList(),
    val filteredScans: List<ScanItem> = emptyList(),
    val totalCount: Int = 0,
    val maliciousCount: Int = 0,
    val suspiciousCount: Int = 0,
    val safeCount: Int = 0,
    val isLoading: Boolean = false
)

class HistoryViewModel(
    private val scanRecordDao: ScanRecordDao
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(ClassificationFilter.ALL)

    val uiState: StateFlow<HistoryUiState> = combine(
        scanRecordDao.getAllScans().catch { emit(emptyList()) },
        _searchQuery,
        _selectedFilter
    ) { scanEntities, query, filter ->
        val domainScans = scanEntities.map { it.toDomain() }

        val maliciousTotal = domainScans.count { it.classification == SecurityClassification.MALICIOUS }
        val suspiciousTotal = domainScans.count { it.classification == SecurityClassification.SUSPICIOUS }
        val safeTotal = domainScans.count { it.classification == SecurityClassification.SAFE }

        val filtered = domainScans.filter { scan ->
            val matchesFilter = when (filter) {
                ClassificationFilter.ALL -> true
                ClassificationFilter.MALICIOUS -> scan.classification == SecurityClassification.MALICIOUS
                ClassificationFilter.SUSPICIOUS -> scan.classification == SecurityClassification.SUSPICIOUS
                ClassificationFilter.SAFE -> scan.classification == SecurityClassification.SAFE
            }

            val matchesQuery = if (query.isBlank()) {
                true
            } else {
                val q = query.trim().lowercase()
                (scan.scannedText?.lowercase()?.contains(q) == true) ||
                    scan.recommendation.lowercase().contains(q) ||
                    scan.detectionReasons.any { it.lowercase().contains(q) } ||
                    scan.extractedUrls.any { it.lowercase().contains(q) } ||
                    scan.sourceCategory.lowercase().contains(q)
            }

            matchesFilter && matchesQuery
        }

        HistoryUiState(
            searchQuery = query,
            selectedFilter = filter,
            allScans = domainScans,
            filteredScans = filtered,
            totalCount = domainScans.size,
            maliciousCount = maliciousTotal,
            suspiciousCount = suspiciousTotal,
            safeCount = safeTotal
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryUiState()
    )

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: ClassificationFilter) {
        _selectedFilter.value = filter
    }

    fun deleteScan(id: String) {
        viewModelScope.launch {
            scanRecordDao.deleteScan(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            scanRecordDao.clearAllScans()
        }
    }
}
