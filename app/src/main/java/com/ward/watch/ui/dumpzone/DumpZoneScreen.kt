package com.ward.watch.ui.dumpzone

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.ward.watch.ui.components.Access
import com.ward.watch.ui.components.AccessCard
import com.ward.watch.ui.components.AccessState
import com.ward.watch.ui.components.TrackLocationWhileVisible
import com.ward.watch.ui.components.WardWatchButton
import com.ward.watch.ui.components.WardWatchScreen
import com.ward.watch.ui.components.rememberLocationAccess
import com.ward.watch.ui.map.DEFAULT_MAP_CENTER
import com.ward.watch.ui.map.toGoogleLatLngs
import com.ward.watch.ui.theme.WardWatchTheme
import com.ward.watch.utils.GisUtils
import kotlinx.coroutines.flow.drop
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DumpZoneScreen(
    viewModel: DumpZoneViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val locationAccess = rememberLocationAccess()

    TrackLocationWhileVisible(enabled = locationAccess.isReady) { viewModel.trackLocation() }

    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            Toast.makeText(context, context.getString(R.string.dump_zone_saved), Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { error ->
            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
        }
    }

    DumpZoneScreenContent(
        uiState = uiState,
        locationAccess = locationAccess,
        onBack = onBack,
        onAddCorner = { viewModel.addCorner(it) },
        onMoveCorner = { index, corner -> viewModel.moveCorner(index, corner) },
        onRemoveLastCorner = { viewModel.removeLastCorner() },
        onClearCorners = { viewModel.clearCorners() },
        onSaveDumpZone = { viewModel.saveDumpZone() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DumpZoneScreenContent(
    uiState: DumpZoneUiState,
    locationAccess: AccessState,
    onBack: () -> Unit,
    onAddCorner: (GisUtils.LatLng) -> Unit,
    onMoveCorner: (Int, GisUtils.LatLng) -> Unit,
    onRemoveLastCorner: () -> Unit,
    onClearCorners: () -> Unit,
    onSaveDumpZone: () -> Unit
) {
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(DEFAULT_MAP_CENTER, 12f)
    }

    // Jump to the inspector once, on the first GPS fix, unless drawing has already started.
    var hasCentred by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.currentLocation) {
        val location = uiState.currentLocation
        if (location != null && !hasCentred) {
            hasCentred = true
            if (uiState.corners.isEmpty()) {
                cameraPositionState.position =
                    CameraPosition.fromLatLngZoom(LatLng(location.latitude, location.longitude), 18f)
            }
        }
    }

    WardWatchScreen(
        title = stringResource(R.string.mark_dump_zone),
        onBack = onBack,
        actions = {
            IconButton(onClick = onClearCorners) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.clear_all))
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = locationAccess.isReady),
                onMapClick = { latLng ->
                    onAddCorner(GisUtils.LatLng(latLng.latitude, latLng.longitude))
                }
            ) {
                uiState.wards.forEach { ward ->
                    // A clickable polygon would swallow the taps that add corners.
                    Polygon(
                        points = remember(ward) { ward.toGoogleLatLngs() },
                        clickable = false,
                        strokeColor = Color.Gray,
                        strokeWidth = 2f,
                        fillColor = Color.Gray.copy(alpha = 0.05f)
                    )
                }

                val googleLatLngs = uiState.corners.map { LatLng(it.latitude, it.longitude) }

                if (googleLatLngs.size >= 3) {
                    Polygon(
                        points = googleLatLngs,
                        strokeColor = if (uiState.isSelfIntersecting) Color.Red else Color.Magenta,
                        strokeWidth = 4f,
                        fillColor = if (uiState.isSelfIntersecting) Color.Red.copy(alpha = 0.2f) else Color.Magenta.copy(alpha = 0.15f)
                    )
                }

                googleLatLngs.forEachIndexed { index, latLng ->
                    key(index) {
                        CornerMarker(
                            number = index + 1,
                            start = latLng,
                            onMoved = { onMoveCorner(index, GisUtils.LatLng(it.latitude, it.longitude)) }
                        )
                    }
                }
            }

            AccessCard(
                state = locationAccess,
                feature = stringResource(R.string.location_feature),
                reason = stringResource(R.string.location_reason_dump_zone),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(16.dp)
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = if (uiState.corners.size < 3) {
                            stringResource(R.string.corners_count_format, uiState.corners.size)
                        } else {
                            stringResource(R.string.corners_ward_format, uiState.corners.size, uiState.assignedWardName.substringBefore(":"))
                        },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = String.format(Locale.US, stringResource(R.string.area_format), uiState.areaMeters, uiState.areaAcres),
                        fontSize = 14.sp,
                        color = Color.DarkGray
                    )
                    Text(
                        text = String.format(Locale.US, stringResource(R.string.perimeter_format), uiState.perimeterMeters),
                        fontSize = 14.sp,
                        color = Color.DarkGray
                    )
                    Text(
                        text = when {
                            uiState.isSelfIntersecting -> stringResource(R.string.self_intersecting_error)
                            uiState.corners.isEmpty() -> stringResource(R.string.tap_map_add_corners)
                            else -> stringResource(R.string.drag_corner_adjust)
                        },
                        fontSize = 13.sp,
                        color = if (uiState.isSelfIntersecting) MaterialTheme.colorScheme.error else Color.Gray
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = onRemoveLastCorner,
                            enabled = uiState.corners.isNotEmpty(),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        ) { Text(stringResource(R.string.undo)) }
                        WardWatchButton(
                            text = stringResource(R.string.save_zone),
                            onClick = onSaveDumpZone,
                            enabled = uiState.corners.size >= 3 && !uiState.isSelfIntersecting,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/** The marker owns its position while it is dragged, and reports every change. */
@Composable
@GoogleMapComposable
private fun CornerMarker(number: Int, start: LatLng, onMoved: (LatLng) -> Unit) {
    val markerState = remember { MarkerState(position = start) }
    val currentOnMoved by rememberUpdatedState(onMoved)
    val titleFormat = stringResource(R.string.corner_marker_title, number)

    LaunchedEffect(markerState) {
        snapshotFlow { markerState.position }
            .drop(1) // the starting position is not a move
            .collect { currentOnMoved(it) }
    }

    Marker(
        state = markerState,
        draggable = true,
        title = titleFormat,
        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET)
    )
}

@Preview(showBackground = true)
@Composable
fun DumpZoneScreenPreview() {
    WardWatchTheme {
        DumpZoneScreenContent(
            uiState = DumpZoneUiState(
                assignedWardName = "Ward 1: Maninagar, Ahmedabad",
                areaMeters = 250.0,
                areaAcres = 0.06,
                perimeterMeters = 65.4,
                corners = listOf(
                    GisUtils.LatLng(23.0030, 72.6070),
                    GisUtils.LatLng(23.0040, 72.6080),
                    GisUtils.LatLng(23.0020, 72.6090)
                )
            ),
            locationAccess = AccessState(Access.READY) {},
            onBack = {},
            onAddCorner = {},
            onMoveCorner = { _, _ -> },
            onRemoveLastCorner = {},
            onClearCorners = {},
            onSaveDumpZone = {}
        )
    }
}
