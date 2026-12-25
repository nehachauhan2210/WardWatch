package com.ward.watch.ui.inspection

import android.content.Context
import android.location.Location
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.ward.watch.R
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.ui.components.AccessCard
import com.ward.watch.ui.components.WardWatchScreen
import com.ward.watch.ui.components.TrackLocationWhileVisible
import com.ward.watch.ui.components.rememberCameraAccess
import com.ward.watch.ui.components.rememberLocationAccess
import com.ward.watch.utils.ImageStampingUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraXScreen(
    viewModel: InspectionViewModel,
    label: String, // "BEFORE" or "AFTER"
    onPhotoCaptured: (String) -> Unit,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val cameraAccess = rememberCameraAccess()
    val locationAccess = rememberLocationAccess()
    TrackLocationWhileVisible(enabled = locationAccess.isReady) { viewModel.trackLocation() }

    val imageCapture = remember { ImageCapture.Builder().build() }
    val previewView = remember { PreviewView(context) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var flashOn by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }

    // Runs again when the user flips the camera, and binds the other lens.
    LaunchedEffect(cameraAccess.isReady, useFrontCamera) {
        if (!cameraAccess.isReady) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val lens = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            try {
                val provider = providerFuture.get()
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, lens, preview, imageCapture)
            } catch (e: Exception) {
                Toast.makeText(context, "Camera could not start: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun takePhoto() {
        val point = uiState.point ?: return
        val location = uiState.currentLocation ?: uiState.checkIn?.location ?: return
        isCapturing = true
        scope.launch {
            try {
                val path = captureStampedPhoto(context, imageCapture, point, location, label)
                onPhotoCaptured(path)
            } catch (e: ImageCaptureException) {
                Toast.makeText(context, "Photo failed: ${e.message}", Toast.LENGTH_LONG).show()
            } catch (e: IOException) {
                Toast.makeText(context, "Photo could not be saved: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isCapturing = false
            }
        }
    }

    WardWatchScreen(title = stringResource(R.string.camera_photo_title, label), onBack = onBack) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (cameraAccess.isReady) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                // Shows what will be burned into the photo.
                val point = uiState.point
                val location = uiState.currentLocation ?: uiState.checkIn?.location
                if (point != null && location != null) {
                    Text(
                        text = stampLines(point, location, label, Date()).joinToString("\n"),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 16.dp, end = 16.dp, bottom = 128.dp)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(12.dp)
                    )
                }

                Button(
                    onClick = { useFrontCamera = !useFrontCamera },
                    enabled = !isCapturing,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 44.dp)
                ) { Text(stringResource(R.string.flip)) }

                Button(
                    onClick = {
                        flashOn = !flashOn
                        imageCapture.flashMode =
                            if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                    },
                    enabled = !isCapturing,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 44.dp)
                ) { Text(if (flashOn) stringResource(R.string.flash_on) else stringResource(R.string.flash_off)) }

                FloatingActionButton(
                    onClick = { if (!isCapturing) takePhoto() },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(32.dp)
                        .size(72.dp)
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(color = Color.White)
                    } else {
                        Icon(
                            Icons.Default.Camera,
                            contentDescription = stringResource(R.string.take_photo_desc),
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            } else {
                AccessCard(
                    state = cameraAccess,
                    feature = stringResource(R.string.camera_feature),
                    reason = stringResource(R.string.camera_reason),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                )
            }
        }
    }
}

/** The stamp text. Used for both the preview and the saved photo, so they always match. */
private fun stampLines(
    point: CollectionPointEntity,
    location: Location,
    label: String,
    time: Date
): List<String> = listOf(
    "${point.name} · $label",
    String.format(
        Locale.US, "%.6f, %.6f  ±%.0f m", location.latitude, location.longitude, location.accuracy
    ),
    SimpleDateFormat("dd MMM yyyy, HH:mm:ss z", Locale.US).format(time),
    point.wardName
)

/** Takes a photo, burns the stamp into it and returns the path of the stamped file. */
private suspend fun captureStampedPhoto(
    context: Context,
    imageCapture: ImageCapture,
    point: CollectionPointEntity,
    location: Location,
    label: String
): String {
    val now = Date()
    val original = File(context.cacheDir, "capture_${now.time}.jpg")
    val stamped = File(context.filesDir, "stamped_${label}_${now.time}.jpg")
    val lines = stampLines(point, location, label, now)
    try {
        imageCapture.takePictureTo(original, context)
        // Decoding and drawing a large photo is slow, so keep it off the main thread.
        withContext(Dispatchers.IO) { ImageStampingUtils.stampImage(original, stamped, lines) }
    } finally {
        original.delete() // never keep an unstamped copy
    }
    return stamped.absolutePath
}

/** Wraps CameraX's callback so that taking a photo reads like normal code. */
private suspend fun ImageCapture.takePictureTo(file: File, context: Context) =
    suspendCancellableCoroutine<Unit> { continuation ->
        takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    continuation.resume(Unit)
                }

                override fun onError(e: ImageCaptureException) {
                    continuation.resumeWithException(e)
                }
            }
        )
    }
