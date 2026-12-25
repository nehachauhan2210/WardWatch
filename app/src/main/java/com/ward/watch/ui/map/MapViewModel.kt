package com.ward.watch.ui.map

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.WardEntity
import com.ward.watch.data.location.LocationTracker
import com.ward.watch.data.repository.WardWatchRepository
import com.ward.watch.utils.CheckInRule
import com.ward.watch.utils.GisUtils
import com.ward.watch.utils.findWardContaining
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class MarkerInfo(
    val point: CollectionPointEntity,
    val distanceText: String,
    val canInspect: Boolean,
    val checkInMessage: String
)

data class MapUiState(
    val wards: List<WardEntity> = emptyList(),
    val points: List<CollectionPointEntity> = emptyList(),
    val currentLocation: Location? = null,
    val currentWardId: String? = null,
    val wardMessage: String = "Finding your location...",
    val selectedMarker: MarkerInfo? = null,
    val isLoading: Boolean = false
)

@HiltViewModel
class MapViewModel @Inject constructor(
    private val repository: WardWatchRepository,
    private val locationTracker: LocationTracker
) : ViewModel() {

    private val _selectedPointId = MutableStateFlow<String?>(null)
    private val _currentLocation = MutableStateFlow<Location?>(null)

    // Recalculated on every GPS fix, so the open bottom sheet stays up to date while walking.
    val uiState: StateFlow<MapUiState> = combine(
        repository.allWards,
        repository.allCollectionPoints,
        _currentLocation,
        _selectedPointId
    ) { wards, points, location, selectedId ->
        val ward = location?.let { findWardContaining(it.toLatLng(), wards) }
        MapUiState(
            wards = wards,
            points = points,
            currentLocation = location,
            currentWardId = ward?.id,
            wardMessage = when {
                location == null -> "Finding your location..."
                ward == null -> "You are outside all wards"
                else -> "You are in ${ward.name}"
            },
            selectedMarker = points.find { it.id == selectedId }?.let { markerInfo(it, location) }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MapUiState(isLoading = true)
    )

    /** Runs until cancelled. The screen cancels it when it is no longer visible. */
    suspend fun trackLocation() {
        locationTracker.getLocationFlow()
            .onCompletion { _currentLocation.value = null } // never show an old position as live
            .catch { }
            .collect { _currentLocation.value = it }
    }

    fun selectPoint(point: CollectionPointEntity) {
        _selectedPointId.value = point.id
    }

    fun clearSelectedMarker() {
        _selectedPointId.value = null
    }

    /** Lets anyone try check-in without travelling to one of the seeded points. */
    fun addTestPointHere() {
        val location = _currentLocation.value ?: return
        val ward = findWardContaining(location.toLatLng(), uiState.value.wards)
        val now = Date()
        val point = CollectionPointEntity(
            id = "test_${now.time}",
            name = "Test point ${SimpleDateFormat("HH:mm:ss", Locale.US).format(now)}",
            type = "Community bin",
            wardId = ward?.id ?: "",
            wardName = ward?.name ?: "Outside all wards",
            status = "Clean",
            latitude = location.latitude,
            longitude = location.longitude,
            lastInspectionDate = "Not inspected yet",
            hasUnsyncedChanges = true,
            serverVersion = 0
        )
        viewModelScope.launch {
            repository.addCollectionPoint(point)
            _selectedPointId.value = point.id
        }
    }

    private fun markerInfo(point: CollectionPointEntity, location: Location?): MarkerInfo {
        if (location == null) {
            return MarkerInfo(point, "Distance unknown", false, "Waiting for your GPS location...")
        }
        val from = location.toLatLng()
        val to = GisUtils.LatLng(point.latitude, point.longitude)
        val distance = GisUtils.calculateDistanceMeters(from, to)
        val direction = GisUtils.calculateCompassDirection(from, to)
        val distanceText = if (distance >= 1000) {
            String.format(Locale.US, "%.1f km", distance / 1000)
        } else {
            "${distance.toInt()} m"
        }
        val checkIn = CheckInRule.evaluate(distance, location.accuracy)
        return MarkerInfo(point, "$distanceText, $direction", checkIn.allowed, checkIn.message)
    }

    private fun Location.toLatLng() = GisUtils.LatLng(latitude, longitude)
}
