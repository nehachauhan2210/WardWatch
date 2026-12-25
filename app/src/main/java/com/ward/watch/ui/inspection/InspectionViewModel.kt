package com.ward.watch.ui.inspection

import android.location.Location
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.InspectionEntity
import com.ward.watch.data.local.entity.PhotoEntity
import com.ward.watch.data.location.LocationTracker
import com.ward.watch.data.repository.WardWatchRepository
import com.ward.watch.utils.CheckInRule
import com.ward.watch.utils.GisUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** Where and when the inspector checked in. Fixed at that moment, whatever GPS does later. */
data class CheckIn(val time: Date, val location: Location, val distanceMeters: Double)

data class InspectionUiState(
    val point: CollectionPointEntity? = null,
    val currentLocation: Location? = null,
    val canCheckIn: Boolean = false,
    val checkInMessage: String = "Waiting for your GPS location...",
    val checkIn: CheckIn? = null,
    val selectedStatus: String = "Clean",
    val fillLevel: Int = 0,
    val notes: String = "",
    val beforePhotoPath: String? = null,
    val afterPhotoPath: String? = null,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false
)

@HiltViewModel
class InspectionViewModel @Inject constructor(
    private val repository: WardWatchRepository,
    private val locationTracker: LocationTracker,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val pointId: String = checkNotNull(savedStateHandle["pointId"])

    private val _uiState = MutableStateFlow(InspectionUiState())
    val uiState: StateFlow<InspectionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val point = repository.getCollectionPointById(pointId)
            _uiState.update { it.copy(point = point) }
        }
    }

    /** Runs until cancelled. The screen cancels it when it is no longer visible. */
    suspend fun trackLocation() {
        locationTracker.getLocationFlow()
            .onCompletion { onLocation(null) } // an old position must not allow check-in
            .catch { }
            .collect { onLocation(it) }
    }

    private fun onLocation(location: Location?) {
        val point = _uiState.value.point
        if (location == null || point == null) {
            _uiState.update {
                it.copy(canCheckIn = false, checkInMessage = "Waiting for your GPS location...")
            }
            return
        }
        val result = CheckInRule.evaluate(distanceBetween(location, point), location.accuracy)
        _uiState.update {
            it.copy(
                currentLocation = location,
                canCheckIn = result.allowed,
                checkInMessage = result.message
            )
        }
    }

    fun startInspection() {
        val state = _uiState.value
        val location = state.currentLocation ?: return
        val point = state.point ?: return
        if (!state.canCheckIn) return
        val checkIn = CheckIn(Date(), location, distanceBetween(location, point))
        _uiState.update { it.copy(checkIn = checkIn) }
    }

    fun setStatus(status: String) {
        _uiState.update { it.copy(selectedStatus = status) }
    }

    fun setFillLevel(level: Int) {
        _uiState.update { it.copy(fillLevel = level) }
    }

    fun setNotes(notes: String) {
        _uiState.update { it.copy(notes = notes) }
    }

    fun setPhotoPath(label: String, path: String) {
        _uiState.update {
            if (label == "BEFORE") it.copy(beforePhotoPath = path) else it.copy(afterPhotoPath = path)
        }
    }

    fun saveInspection() {
        val state = _uiState.value
        val point = state.point ?: return
        val checkIn = state.checkIn ?: return
        val beforePath = state.beforePhotoPath ?: return
        val afterPath = state.afterPhotoPath ?: return
        if (state.isSaving) return // ignore a double tap

        val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val inspectionId = "insp_${System.currentTimeMillis()}"
        val inspection = InspectionEntity(
            id = inspectionId,
            pointId = point.id,
            checkInTime = format.format(checkIn.time),
            latitude = checkIn.location.latitude,
            longitude = checkIn.location.longitude,
            accuracy = checkIn.location.accuracy,
            status = state.selectedStatus,
            fillLevel = state.fillLevel,
            notes = state.notes
        )
        val photos = listOf(
            PhotoEntity("${inspectionId}_before", inspectionId, "BEFORE", beforePath),
            PhotoEntity("${inspectionId}_after", inspectionId, "AFTER", afterPath)
        )

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            repository.saveInspection(inspection, photos, format.format(Date()))
            _uiState.update { it.copy(isSaved = true) }
        }
    }

    private fun distanceBetween(location: Location, point: CollectionPointEntity): Double =
        GisUtils.calculateDistanceMeters(
            GisUtils.LatLng(location.latitude, location.longitude),
            GisUtils.LatLng(point.latitude, point.longitude)
        )
}
