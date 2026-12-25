package com.ward.watch.ui.points

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.WardEntity
import com.ward.watch.data.repository.WardWatchRepository
import com.ward.watch.data.sync.PointConflict
import com.ward.watch.data.sync.SyncManager
import com.ward.watch.data.sync.SyncResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CollectionPointsUiState(
    val points: List<CollectionPointEntity> = emptyList(),
    val wards: List<WardEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedWard: String? = null,
    val selectedStatus: String? = null,
    val pendingSyncCount: Int = 0,
    val isSyncing: Boolean = false,
    val conflict: PointConflict? = null,
    val syncMessage: String? = null,
    val isLoading: Boolean = false
)

private data class Filters(val query: String, val wardId: String?, val status: String?)

private data class SyncState(
    val isSyncing: Boolean = false,
    val conflicts: List<PointConflict> = emptyList(), // shown to the user one at a time
    val message: String? = null
)

@HiltViewModel
class CollectionPointsViewModel @Inject constructor(
    repository: WardWatchRepository,
    private val syncManager: SyncManager
) : ViewModel() {

    private val _filters = MutableStateFlow(Filters(query = "", wardId = null, status = null))
    private val _sync = MutableStateFlow(SyncState())

    val uiState: StateFlow<CollectionPointsUiState> = combine(
        repository.allCollectionPoints,
        repository.allWards,
        repository.pendingSyncCount,
        _filters,
        _sync
    ) { points, wards, pendingCount, filters, sync ->
        CollectionPointsUiState(
            points = points.filter { point ->
                point.name.contains(filters.query.trim(), ignoreCase = true) &&
                    (filters.wardId == null || point.wardId == filters.wardId) &&
                    (filters.status == null || point.status == filters.status)
            },
            wards = wards,
            searchQuery = filters.query,
            selectedWard = filters.wardId,
            selectedStatus = filters.status,
            pendingSyncCount = pendingCount,
            isSyncing = sync.isSyncing,
            conflict = sync.conflicts.firstOrNull(),
            syncMessage = sync.message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CollectionPointsUiState(isLoading = true)
    )

    fun setSearchQuery(query: String) = _filters.update { it.copy(query = query) }

    fun setSelectedWard(wardId: String?) = _filters.update { it.copy(wardId = wardId) }

    fun setSelectedStatus(status: String?) = _filters.update { it.copy(status = status) }

    fun syncNow() {
        if (_sync.value.isSyncing) return
        _sync.value = SyncState(isSyncing = true)
        viewModelScope.launch {
            _sync.value = when (val result = syncManager.syncAll()) {
                is SyncResult.Success -> SyncState(message = "All changes synced.")
                is SyncResult.ConflictsFound -> SyncState(conflicts = result.conflicts)
                is SyncResult.Error -> SyncState(message = result.message)
            }
        }
    }

    fun resolveConflict(keepLocal: Boolean) {
        val conflict = _sync.value.conflicts.firstOrNull() ?: return
        // Close this dialog first, so a double tap cannot answer the next conflict.
        _sync.update { it.copy(conflicts = it.conflicts.drop(1)) }
        viewModelScope.launch {
            syncManager.resolveConflict(conflict, keepLocal)
            // When every conflict is answered, sync again to send the "keep mine" versions.
            if (_sync.value.conflicts.isEmpty()) syncNow()
        }
    }

    fun clearSyncMessage() = _sync.update { it.copy(message = null) }
}
