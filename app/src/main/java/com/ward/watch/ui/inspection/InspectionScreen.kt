package com.ward.watch.ui.inspection

import android.graphics.BitmapFactory
import android.location.Location
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import com.ward.watch.R
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.ui.components.Access
import com.ward.watch.ui.components.AccessCard
import com.ward.watch.ui.components.AccessState
import com.ward.watch.ui.components.TrackLocationWhileVisible
import com.ward.watch.ui.components.WardWatchButton
import com.ward.watch.ui.components.WardWatchScreen
import com.ward.watch.ui.components.WardWatchTextField
import com.ward.watch.ui.components.rememberLocationAccess
import com.ward.watch.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectionScreen(
    viewModel: InspectionViewModel,
    onNavigateToCamera: (String) -> Unit,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val locationAccess = rememberLocationAccess()

    TrackLocationWhileVisible(enabled = locationAccess.isReady) { viewModel.trackLocation() }

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) {
            Toast.makeText(context, context.getString(R.string.inspection_saved), Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    InspectionScreenContent(
        uiState = uiState,
        locationAccess = locationAccess,
        onStartInspection = { viewModel.startInspection() },
        onSetStatus = { viewModel.setStatus(it) },
        onSetFillLevel = { viewModel.setFillLevel(it) },
        onSetNotes = { viewModel.setNotes(it) },
        onSaveInspection = { viewModel.saveInspection() },
        onNavigateToCamera = onNavigateToCamera,
        onBack = onBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectionScreenContent(
    uiState: InspectionUiState,
    locationAccess: AccessState,
    onStartInspection: () -> Unit,
    onSetStatus: (String) -> Unit,
    onSetFillLevel: (Int) -> Unit,
    onSetNotes: (String) -> Unit,
    onSaveInspection: () -> Unit,
    onNavigateToCamera: (String) -> Unit,
    onBack: () -> Unit
) {
    WardWatchScreen(title = uiState.point?.name ?: stringResource(R.string.inspection), onBack = onBack) { innerPadding ->
        val point = uiState.point
        if (point == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@WardWatchScreen
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "${point.type} · ${point.wardName.substringBefore(":")}",
                fontSize = 14.sp,
                color = Color.DarkGray
            )

            AccessCard(
                state = locationAccess,
                feature = stringResource(R.string.location_feature),
                reason = stringResource(R.string.location_reason_inspection)
            )

            CheckInPill(uiState)

            if (uiState.checkIn == null) {
                WardWatchButton(
                    text = stringResource(R.string.start_inspection),
                    onClick = onStartInspection,
                    enabled = uiState.canCheckIn
                )
            } else {
                SectionTitle(stringResource(R.string.status))
                // Chips keep their natural width, so "Overflowing" never wraps.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Clean", "Overflowing", "Damaged").forEach { status ->
                        FilterChip(
                            selected = uiState.selectedStatus == status,
                            onClick = { onSetStatus(status) },
                            label = { Text(status, maxLines = 1) },
                            shape = RoundedCornerShape(20.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionTitle(stringResource(R.string.fill_level))
                    Text(text = "${uiState.fillLevel} %", color = Color.DarkGray)
                }
                // Only 0, 25, 50, 75 and 100 are allowed, so the slider snaps to those.
                FillLevelSlider(level = uiState.fillLevel, onChange = onSetFillLevel)

                SectionTitle(stringResource(R.string.photos))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PhotoBox(
                        label = stringResource(R.string.photo_before),
                        path = uiState.beforePhotoPath,
                        onClick = { onNavigateToCamera("BEFORE") },
                        modifier = Modifier.weight(1f)
                    )
                    PhotoBox(
                        label = stringResource(R.string.photo_after),
                        path = uiState.afterPhotoPath,
                        onClick = { onNavigateToCamera("AFTER") },
                        modifier = Modifier.weight(1f)
                    )
                }

                SectionTitle(stringResource(R.string.notes))
                WardWatchTextField(
                    value = uiState.notes,
                    onValueChange = onSetNotes,
                    placeholder = stringResource(R.string.notes_placeholder),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))
                WardWatchButton(
                    text = stringResource(R.string.save_inspection),
                    onClick = onSaveInspection,
                    enabled = uiState.beforePhotoPath != null && uiState.afterPhotoPath != null,
                    isLoading = uiState.isSaving
                )
                if (uiState.beforePhotoPath == null || uiState.afterPhotoPath == null) {
                    Text(
                        text = stringResource(R.string.photos_needed_warning),
                        fontSize = 12.sp,
                        color = Color.Gray,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

/** A slider with a round thumb that snaps to 0, 25, 50, 75 and 100. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FillLevelSlider(level: Int, onChange: (Int) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val colors = SliderDefaults.colors(
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = SliderInactiveTrack,
        activeTickColor = Color.Transparent,
        inactiveTickColor = Color.Transparent
    )
    Slider(
        value = level.toFloat(),
        onValueChange = { onChange((it / 25f).roundToInt() * 25) },
        valueRange = 0f..100f,
        steps = 3,
        interactionSource = interaction,
        colors = colors,
        thumb = {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .border(3.dp, Color.White, CircleShape)
            )
        },
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                colors = colors,
                drawStopIndicator = null,
                thumbTrackGapSize = 0.dp,
                modifier = Modifier.height(8.dp)
            )
        }
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

/** Green when check-in is possible or done, red with the reason when it is not. */
@Composable
private fun CheckInPill(uiState: InspectionUiState) {
    val checkIn = uiState.checkIn
    val isGood = checkIn != null || uiState.canCheckIn
    val message = if (checkIn != null) {
        val time = SimpleDateFormat("HH:mm", Locale.US).format(checkIn.time)
        stringResource(R.string.checked_in_format, time, checkIn.distanceMeters.toInt(), checkIn.location.accuracy.toInt())
    } else {
        uiState.checkInMessage
    }

    Text(
        text = message,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = if (isGood) GoodText else BadText,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isGood) GoodBackground else BadBackground, RoundedCornerShape(10.dp))
            .border(1.5.dp, if (isGood) StatusClean else StatusDamaged, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    )
}

/** Shows the stamped photo once taken; before that, a dashed box inviting the user to take it. */
@Composable
private fun PhotoBox(
    label: String,
    path: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // A smaller copy is enough for a preview, and decoding stays off the main thread.
    val photo by produceState<ImageBitmap?>(initialValue = null, path) {
        value = path?.let {
            withContext(Dispatchers.IO) {
                val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(it, options)?.asImageBitmap()
            }
        }
    }
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .height(130.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = photo
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "$label photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = stringResource(R.string.retake_photo_format, label),
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(6.dp)
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = Color.Gray,
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    )
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color.Gray)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = stringResource(R.string.add_photo_format, label), color = Color.DarkGray, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun InspectionScreenPreview() {
    val samplePoint = CollectionPointEntity(
        id = "cp_1",
        name = "Maninagar Community bin 1",
        type = "Community bin",
        wardId = "ward_1",
        wardName = "Ward 1: Maninagar, Ahmedabad",
        status = "Clean",
        latitude = 23.0,
        longitude = 72.6,
        lastInspectionDate = "2026-12-18 10:30"
    )
    MaterialTheme {
        InspectionScreenContent(
            uiState = InspectionUiState(
                point = samplePoint,
                selectedStatus = "Clean",
                fillLevel = 50,
                canCheckIn = true,
                checkIn = CheckIn(
                    time = Date(),
                    distanceMeters = 10.0,
                    location = Location("").apply { accuracy = 5f }
                )
            ),
            locationAccess = AccessState(Access.READY) {},
            onStartInspection = {},
            onSetStatus = {},
            onSetFillLevel = {},
            onSetNotes = {},
            onSaveInspection = {},
            onNavigateToCamera = {},
            onBack = {}
        )
    }
}
