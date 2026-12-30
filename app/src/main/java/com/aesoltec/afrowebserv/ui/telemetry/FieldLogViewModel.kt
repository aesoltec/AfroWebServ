package com.aesoltec.afrowebserv.ui.telemetry

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.telemetry.FieldLogRepository
import com.aesoltec.afrowebserv.data.telemetry.FieldMetricEntity
import com.aesoltec.afrowebserv.data.telemetry.FieldSyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SyncFilterOption(val label: String) {
    ALL("Tous"),
    PENDING("En attente"),
    SYNCED("Synchronisés")
}

data class FieldLogUiState(
    val allMetrics: List<FieldMetricEntity> = emptyList(),
    val filteredMetrics: List<FieldMetricEntity> = emptyList(),
    val pendingCount: Int = 0,
    val syncedCount: Int = 0,
    val selectedCategory: String? = null,
    val syncFilter: SyncFilterOption = SyncFilterOption.ALL
)

class FieldLogViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FieldLogRepository.getInstance(application)

    private val selectedCategory = MutableStateFlow<String?>(null)
    private val syncFilter = MutableStateFlow(SyncFilterOption.ALL)

    val uiState: StateFlow<FieldLogUiState> = combine(
        repository.observeAllMetrics(),
        selectedCategory,
        syncFilter
    ) { metrics, category, syncOpt ->
        val filtered = metrics.filter { m ->
            val matchCat = category == null || m.category == category
            val matchSync = when (syncOpt) {
                SyncFilterOption.ALL -> true
                SyncFilterOption.PENDING -> m.syncStatus == FieldSyncStatus.PENDING
                SyncFilterOption.SYNCED -> m.syncStatus == FieldSyncStatus.SYNCED
            }
            matchCat && matchSync
        }
        val pending = metrics.count { it.syncStatus == FieldSyncStatus.PENDING }
        val synced = metrics.count { it.syncStatus == FieldSyncStatus.SYNCED }
        FieldLogUiState(
            allMetrics = metrics,
            filteredMetrics = filtered,
            pendingCount = pending,
            syncedCount = synced,
            selectedCategory = category,
            syncFilter = syncOpt
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FieldLogUiState()
    )

    fun setCategoryFilter(category: String?) {
        selectedCategory.value = category
    }

    fun setSyncFilter(option: SyncFilterOption) {
        syncFilter.value = option
    }

    fun buildSyncBundleJson(pendingOnly: Boolean): String {
        val list = uiState.value.allMetrics
        val target = if (pendingOnly) {
            list.filter { it.syncStatus == FieldSyncStatus.PENDING }
        } else {
            list
        }
        return repository.buildOfflineSyncBundleJson(target)
    }

    fun buildCsvReport(): String = repository.buildCsvReport(uiState.value.filteredMetrics)

    fun markAllPendingSynced() {
        viewModelScope.launch {
            repository.markAllPendingSynced()
        }
    }

    fun markMetricSynced(id: Long) {
        viewModelScope.launch {
            repository.markBatchSynced(listOf(id))
        }
    }

    fun deleteMetric(id: Long) {
        viewModelScope.launch {
            repository.deleteMetric(id)
        }
    }

    fun clearSynced() {
        viewModelScope.launch {
            repository.clearSynced()
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repository.clearAll()
        }
    }
}
