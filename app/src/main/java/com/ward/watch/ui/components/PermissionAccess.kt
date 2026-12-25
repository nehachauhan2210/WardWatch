package com.ward.watch.ui.components

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import com.ward.watch.R

/** What the user still has to do before a feature works. READY means nothing. */
enum class Access { READY, ASK, BLOCKED, LOCATION_OFF }

class AccessState(val access: Access, val fix: () -> Unit) {
    val isReady: Boolean get() = access == Access.READY
}

@Composable
fun rememberCameraAccess(): AccessState =
    rememberAccess(arrayOf(Manifest.permission.CAMERA), Manifest.permission.CAMERA, needsLocationOn = false)

@Composable
fun rememberLocationAccess(): AccessState =
    // Android 12+ ignores a request for precise location unless approximate is asked for too.
    rememberAccess(
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        Manifest.permission.ACCESS_FINE_LOCATION,
        needsLocationOn = true
    )

@Composable
private fun rememberAccess(
    permissions: Array<String>,
    required: String,
    needsLocationOn: Boolean
): AccessState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var granted by remember { mutableStateOf(isGranted(context, required)) }
    var locationOn by remember { mutableStateOf(isLocationOn(context)) }
    var blocked by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = isGranted(context, required)
        // Refused, and Android will not show its dialog again: only Settings can help now.
        val canAskAgain = context.findActivity()
            ?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, required) } ?: false
        blocked = !granted && !canAskAgain
    }

    // The user may come back from Settings, or toggle location in the quick settings panel.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = isGranted(context, required)
                locationOn = isLocationOn(context)
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                locationOn = isLocationOn(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            context.unregisterReceiver(receiver)
        }
    }

    val access = when {
        !granted && blocked -> Access.BLOCKED
        !granted -> Access.ASK
        needsLocationOn && !locationOn -> Access.LOCATION_OFF
        else -> Access.READY
    }
    return AccessState(access) {
        when (access) {
            Access.ASK -> launcher.launch(permissions)
            Access.BLOCKED -> context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
            Access.LOCATION_OFF -> context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            Access.READY -> Unit
        }
    }
}

/** Explains why the feature needs access, with one button that fixes it. */
@Composable
fun AccessCard(state: AccessState, feature: String, reason: String, modifier: Modifier = Modifier) {
    if (state.isReady) return
    val titleLoc = when (state.access) {
        Access.LOCATION_OFF -> stringResource(R.string.location_off_title)
        Access.BLOCKED -> stringResource(R.string.permission_blocked_title, feature)
        else -> stringResource(R.string.permission_needed_title, feature)
    }
    val bodyLoc = when (state.access) {
        Access.LOCATION_OFF -> reason
        Access.BLOCKED -> stringResource(R.string.permission_blocked_body, reason)
        else -> reason
    }
    val buttonLoc = when (state.access) {
        Access.LOCATION_OFF -> stringResource(R.string.turn_on_location)
        Access.BLOCKED -> stringResource(R.string.open_settings)
        else -> stringResource(R.string.allow_permission, feature)
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(titleLoc, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(bodyLoc)
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = state.fix) { Text(buttonLoc) }
        }
    }
}

/** Runs [track] only while this screen is visible, and cancels it as soon as it is not. */
@Composable
fun TrackLocationWhileVisible(enabled: Boolean, track: suspend () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, enabled) {
        if (enabled) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { track() }
        }
    }
}

private fun isGranted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun isLocationOn(context: Context): Boolean =
    LocationManagerCompat.isLocationEnabled(
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    )

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
