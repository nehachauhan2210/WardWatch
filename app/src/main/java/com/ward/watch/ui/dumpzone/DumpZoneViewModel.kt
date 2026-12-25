package com.ward.watch.ui.dumpzone

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ward.watch.data.local.entity.DumpZoneEntity
import com.ward.watch.data.local.entity.WardEntity
import com.ward.watch.data.location.LocationTracker
import com.ward.watch.data.repository.WardWatchRepository
import com.ward.watch.utils.GisUtils
import com.ward.watch.utils.PolygonJson
import com.ward.watch.utils.findWardContaining
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

private const val SQUARE_METERS_PER_ACRE = 4046.8564224

data class DumpZoneUiState(
    val corners: List<GisUtils.LatLng> = emptyList(),
    val wards: List<WardEntity> = emptyList(),
    val currentLocation: Location? = null,
    val areaMeters: Double = 0.0,
    val areaAcres: Double = 0.0,
    val perimeterMeters: Double = 0.0,
    val assignedWardName: String = "Outside all wards",
    val isSelfIntersecting: Boolean = false,
    val errorMessage: String? = null,
    val saveSuccess: Boolean = false,
    val isLoading: Boolean = false
)

@HiltViewModel
class DumpZoneViewModel @Inject constructor(
    private val repository: WardWatchRepository,
    private val locationTracker: LocationTracker
) : ViewModel() {

    private val _corners = MutableStateFlow<List<GisUtils.LatLng>>(emptyList())
    private val _currentLocation = MutableStateFlow<Location?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _saveSuccess = MutableStateFlow(false)

    val uiState: StateFlow<DumpZoneUiState> = combine(
        _corners,
        repository.allWards,
        _currentLocation,
        _errorMessage,
        _saveSuccess
    ) { corners, wards, location, error, success ->
        describeZone(corners, wards).copy(
            currentLocation = location,
            errorMessage = error,
            saveSuccess = success
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DumpZoneUiState(isLoading = true)
    )

    /** Runs until cancelled. The screen cancels it when it is no longer visible. */
    suspend fun trackLocation() {
        locationTracker.getLocationFlow()
            .catch { }
            .collect { _currentLocation.value = it }
    }

    fun addCorner(latLng: GisUtils.LatLng) = editCorners { it + latLng }

    fun moveCorner(index: Int, latLng: GisUtils.LatLng) = editCorners { corners ->
        corners.mapIndexed { i, corner -> if (i == index) latLng else corner }
    }

    fun removeLastCorner() = editCorners { it.dropLast(1) }

    fun clearCorners() = editCorners { emptyList() }

    private fun editCorners(change: (List<GisUtils.LatLng>) -> List<GisUtils.LatLng>) {
        _corners.update(change)
        _errorMessage.value = null
    }

    fun saveDumpZone() {
        // Measure the current corners again rather than trusting what was last drawn.
        val zone = describeZone(_corners.value, uiState.value.wards)
        if (zone.corners.size < 3) {
            _errorMessage.value = "A dump zone needs at least 3 corners."
            return
        }
        if (zone.isSelfIntersecting) {
            _errorMessage.value = "Cannot save: the boundary crosses itself. Drag a corner to fix it."
            return
        }

        val now = Date()
        val dumpZone = DumpZoneEntity(
            id = "dz_${now.time}",
            polygonJson = PolygonJson.encode(zone.corners),
            areaMeters = zone.areaMeters,
            areaAcres = zone.areaAcres,
            perimeterMeters = zone.perimeterMeters,
            assignedWardName = zone.assignedWardName,
            createdAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(now)
        )
        viewModelScope.launch {
            repository.saveDumpZone(dumpZone)
            _saveSuccess.value = true
        }
    }

    private fun describeZone(corners: List<GisUtils.LatLng>, wards: List<WardEntity>): DumpZoneUiState {
        val area = GisUtils.calculatePolygonAreaMeters2(corners)
        val centre = GisUtils.calculatePolygonCentroid(corners)
        val ward = if (corners.size >= 3) findWardContaining(centre, wards) else null
        return DumpZoneUiState(
            corners = corners,
            wards = wards,
            areaMeters = area,
            areaAcres = area / SQUARE_METERS_PER_ACRE,
            perimeterMeters = GisUtils.calculatePerimeterMeters(corners),
            assignedWardName = when {
                corners.size < 3 -> "-"
                else -> ward?.name ?: "Outside all wards"
            },
            isSelfIntersecting = GisUtils.isPolygonSelfIntersecting(corners)
        )
    }
}
