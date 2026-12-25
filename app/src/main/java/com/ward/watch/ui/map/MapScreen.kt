package com.ward.watch.ui.map

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import com.ward.watch.R
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.WardEntity
import com.ward.watch.ui.components.Access
import com.ward.watch.ui.components.AccessCard
import com.ward.watch.ui.components.AccessState
import com.ward.watch.ui.components.TrackLocationWhileVisible
import com.ward.watch.ui.components.WardWatchButton
import com.ward.watch.ui.components.WardWatchScreen
import com.ward.watch.ui.components.rememberLocationAccess
import com.ward.watch.ui.theme.BaseLight
import com.ward.watch.utils.PolygonJson

val DEFAULT_MAP_CENTER = LatLng(23.0225, 72.5714) // Ahmedabad, until the first GPS fix

fun WardEntity.toGoogleLatLngs(): List<LatLng> =
    PolygonJson.decode(boundaryPolygonJson).map { LatLng(it.latitude, it.longitude) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    onStartInspection: (String) -> Unit,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val locationAccess = rememberLocationAccess()

    TrackLocationWhileVisible(enabled = locationAccess.isReady) { viewModel.trackLocation() }

    MapScreenContent(
        uiState = uiState,
        locationAccess = locationAccess,
        onBack = onBack,
        onAddTestPoint = { viewModel.addTestPointHere() },
        onStartInspection = { pointId ->
            viewModel.clearSelectedMarker()
            onStartInspection(pointId)
        },
        onSelectPoint = { viewModel.selectPoint(it) },
        onClearSelectedMarker = { viewModel.clearSelectedMarker() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreenContent(
    uiState: MapUiState,
    locationAccess: AccessState,
    onBack: () -> Unit,
    onAddTestPoint: () -> Unit,
    onStartInspection: (String) -> Unit,
    onSelectPoint: (CollectionPointEntity) -> Unit,
    onClearSelectedMarker: () -> Unit
) {
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(DEFAULT_MAP_CENTER, 12f)
    }

    // Move to the inspector once, on the first GPS fix.
    var hasCentred by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.currentLocation) {
        val location = uiState.currentLocation
        if (location != null && !hasCentred) {
            hasCentred = true
            cameraPositionState.position =
                CameraPosition.fromLatLngZoom(LatLng(location.latitude, location.longitude), 14f)
        }
    }

    WardWatchScreen(title = stringResource(R.string.map), onBack = onBack) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = locationAccess.isReady),
                uiSettings = MapUiSettings(myLocationButtonEnabled = true)
            ) {
                uiState.wards.forEach { ward ->
                    val isCurrentWard = ward.id == uiState.currentWardId
                    Polygon(
                        points = remember(ward) { ward.toGoogleLatLngs() },
                        strokeColor = if (isCurrentWard) Color.Blue else Color.DarkGray,
                        strokeWidth = if (isCurrentWard) 8f else 3f,
                        fillColor = if (isCurrentWard) Color.Blue.copy(alpha = 0.15f) else Color.Transparent
                    )
                }

                uiState.points.forEach { point ->
                    val hue = when (point.status.lowercase()) {
                        "clean" -> BitmapDescriptorFactory.HUE_GREEN
                        "overflowing" -> BitmapDescriptorFactory.HUE_ORANGE
                        "damaged" -> BitmapDescriptorFactory.HUE_RED
                        else -> BitmapDescriptorFactory.HUE_AZURE
                    }

                    Marker(
                        state = MarkerState(position = LatLng(point.latitude, point.longitude)),
                        title = point.name,
                        snippet = "${point.wardName} - ${point.status}",
                        icon = BitmapDescriptorFactory.defaultMarker(hue),
                        onClick = {
                            onSelectPoint(point)
                            true
                        }
                    )
                }
            }

            if (locationAccess.isReady) {
                // Padding on the right keeps the map's own my-location button reachable.
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.9f),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 16.dp, top = 12.dp, end = 72.dp)
                ) {
                    Text(
                        text = uiState.wardMessage,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.DarkGray,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            AccessCard(
                state = locationAccess,
                feature = stringResource(R.string.location_feature),
                reason = stringResource(R.string.location_reason_map),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(16.dp)
            )

            if (uiState.currentLocation != null) {
                Button(
                    onClick = onAddTestPoint,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 40.dp)
                ) {
                    Text(stringResource(R.string.add_test_point))
                }
            }

            uiState.selectedMarker?.let { markerInfo ->
                ModalBottomSheet(
                    onDismissRequest = onClearSelectedMarker,
                    sheetState = rememberModalBottomSheetState()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Text(
                            text = markerInfo.point.name,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.ward_label, markerInfo.point.wardName),
                            fontSize = 14.sp,
                            color = Color.DarkGray
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.type_status_label, markerInfo.point.type, markerInfo.point.status),
                            fontSize = 14.sp,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = markerInfo.distanceText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = markerInfo.checkInMessage, fontSize = 13.sp, color = Color.DarkGray)
                        Spacer(modifier = Modifier.height(8.dp))
                        WardWatchButton(
                            text = if (markerInfo.canInspect) stringResource(R.string.start_inspection) else stringResource(R.string.get_within_30m),
                            onClick = { onStartInspection(markerInfo.point.id) },
                            enabled = markerInfo.canInspect
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MapScreenPreview() {
    MaterialTheme {
        MapScreenContent(
            uiState = MapUiState(
                wardMessage = "You are in Ward 1: Maninagar, Ahmedabad"
            ),
            locationAccess = AccessState(Access.READY) {},
            onBack = {},
            onAddTestPoint = {},
            onStartInspection = {},
            onSelectPoint = {},
            onClearSelectedMarker = {}
        )
    }
}
