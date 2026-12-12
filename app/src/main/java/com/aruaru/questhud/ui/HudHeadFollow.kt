package com.aruaru.questhud.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.xr.arcore.ArDevice
import androidx.xr.arcore.TrackingState
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.spatial.ExperimentalFollowingSubspaceApi
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialBoxScope
import androidx.xr.compose.subspace.animation.follow.FollowMode
import androidx.xr.compose.subspace.animation.follow.FollowTarget
import androidx.xr.compose.subspace.animation.follow.FollowThresholds
import androidx.xr.runtime.Config
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import com.aruaru.questhud.navigation.headYawDegrees

/** Mirrors androidx.xr.runtime.manifest.HEAD_TRACKING; required for device (head) tracking. */
internal const val HEAD_TRACKING_PERMISSION = "android.permission.HEAD_TRACKING"

/** About 30 updates per second is smooth for a compass and keeps recomposition cheap. */
private const val HEAD_YAW_MIN_INTERVAL_MS = 33L

enum class HeadTrackingStatus {
    /** Waiting for the permission answer or the session configuration. */
    PENDING,
    /** Head pose is available: the compass turns with the head and App follow can work. */
    ACTIVE,
    /** Permission denied: compass falls back to the rotation-vector sensor, no App follow. */
    PERMISSION_DENIED,
    /** The XR runtime refused device tracking. */
    UNAVAILABLE,
}

class HeadTrackingController internal constructor(
    val status: HeadTrackingStatus,
    val session: Session?,
    val retry: () -> Unit,
    /** The system no longer shows the permission dialog; only app settings can grant it. */
    val permissionPermanentlyDenied: Boolean = false,
    val openAppSettings: () -> Unit = {},
)

/**
 * Enables head (device) tracking for the spatial HUD. The permission is requested once
 * automatically because both the compass heading and App follow need head pose; after a
 * denial the settings panel offers [HeadTrackingController.retry], or, once the system stops
 * showing the dialog, [HeadTrackingController.openAppSettings]. The grant is re-read on every
 * resume, so enabling it in Android settings takes effect when the user comes back.
 */
@Composable
fun rememberHeadTracking(): HeadTrackingController {
    val context = LocalContext.current
    val session: Session? = LocalSession.current
    var permissionGranted by remember { mutableStateOf(hasHeadTrackingPermission(context)) }
    var permissionAsked by rememberSaveable { mutableStateOf(false) }
    var trackingResult by remember { mutableStateOf<Boolean?>(null) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    val activity = remember(context) { context.findActivity() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        permissionAsked = true
        permanentlyDenied = isPermanentlyDenied(activity, granted, asked = true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // Android settings can grant or revoke the permission without an activity result.
        val granted = hasHeadTrackingPermission(context)
        permissionGranted = granted
        permanentlyDenied = isPermanentlyDenied(activity, granted, permissionAsked)
    }
    LaunchedEffect(session) {
        if (session != null && !permissionGranted && !permissionAsked) {
            permissionAsked = true
            launcher.launch(HEAD_TRACKING_PERMISSION)
        }
    }
    LaunchedEffect(session, permissionGranted) {
        trackingResult = if (session != null && permissionGranted) enableDeviceTracking(session) else null
    }
    val status = when {
        session == null -> HeadTrackingStatus.UNAVAILABLE
        trackingResult == true -> HeadTrackingStatus.ACTIVE
        trackingResult == false -> HeadTrackingStatus.UNAVAILABLE
        permissionGranted || !permissionAsked -> HeadTrackingStatus.PENDING
        else -> HeadTrackingStatus.PERMISSION_DENIED
    }
    return HeadTrackingController(
        status = status,
        session = session,
        retry = {
            if (!permissionGranted) launcher.launch(HEAD_TRACKING_PERMISSION)
            else if (session != null) trackingResult = enableDeviceTracking(session)
        },
        permissionPermanentlyDenied = status == HeadTrackingStatus.PERMISSION_DENIED && permanentlyDenied,
        openAppSettings = { openAppDetailsSettings(context) },
    )
}

/**
 * After a denial, a false rationale means the system will not show the dialog again (it is also
 * false before the first request, hence [asked]).
 */
private fun isPermanentlyDenied(activity: Activity?, granted: Boolean, asked: Boolean): Boolean =
    asked && !granted && activity != null &&
        !activity.shouldShowRequestPermissionRationale(HEAD_TRACKING_PERMISSION)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    if (context.findActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * Streams the head's clockwise yaw (degrees) from the glasses' own tracking, throttled to about
 * 30 Hz. Reports [onHeadUnavailable] when tracking is lost or this effect leaves composition.
 */
@Composable
fun HeadYawEffect(
    tracking: HeadTrackingController,
    onHeadYaw: (Double) -> Unit,
    onHeadUnavailable: () -> Unit,
) {
    val currentOnYaw by rememberUpdatedState(onHeadYaw)
    val currentOnUnavailable by rememberUpdatedState(onHeadUnavailable)
    val session = tracking.session
    val active = tracking.status == HeadTrackingStatus.ACTIVE
    LaunchedEffect(session, active) {
        if (session == null || !active) {
            currentOnUnavailable()
            return@LaunchedEffect
        }
        val device = runCatching { ArDevice.getInstance(session) }.getOrNull()
        if (device == null) {
            currentOnUnavailable()
            return@LaunchedEffect
        }
        var lastEmitMs = 0L
        try {
            device.state.collect { state ->
                if (state.trackingState != TrackingState.TRACKING) {
                    currentOnUnavailable()
                    return@collect
                }
                val now = SystemClock.uptimeMillis()
                if (now - lastEmitMs < HEAD_YAW_MIN_INTERVAL_MS) return@collect
                val rotation = state.devicePose.rotation
                headYawDegrees(rotation.x, rotation.y, rotation.z, rotation.w)?.let { yaw ->
                    lastEmitMs = now
                    currentOnYaw(yaw)
                }
            }
        } finally {
            currentOnUnavailable()
        }
    }
}

/**
 * Puts the HUD on the latest head pose every frame. [FollowMode.tight] still eases (87 ms
 * half-life in Compose XR 1.0.0-rc01); that version takes the whole step for 1 ms or less.
 */
@OptIn(ExperimentalFollowingSubspaceApi::class)
private fun instantFollow(): FollowMode =
    FollowMode.soft(halfLifeMillis = 1L, startDelay = 0L, startThresholds = FollowThresholds.Zero)

/**
 * Hosts the spatial HUD.
 *
 * [HudFollowMode.DEVICE_LOCK] (default) normally runs in Home Space as a 2D window (see
 * [XrSpaceModeEffect]), where the system can keep it in view; if the app is in Full Space anyway,
 * a plain [Subspace] keeps the HUD still. The other modes move the HUD after the head pose.
 */
@OptIn(ExperimentalFollowingSubspaceApi::class)
@Composable
fun HudSubspace(
    followMode: HudFollowMode,
    tracking: HeadTrackingController?,
    content: @Composable SpatialBoxScope.() -> Unit,
) {
    if (followMode != HudFollowMode.DEVICE_LOCK && tracking?.status == HeadTrackingStatus.ACTIVE && tracking.session != null) {
        // A new mode needs a new follow target, so the subspace restarts with it.
        key(followMode) {
            val target = remember {
                FollowTarget.view(if (followMode == HudFollowMode.APP_FOLLOW) instantFollow() else FollowMode.tight())
            }
            Subspace(follow = target) { content() }
        }
    } else {
        Subspace { content() }
    }
}

private fun hasHeadTrackingPermission(context: Context): Boolean =
    context.checkSelfPermission(HEAD_TRACKING_PERMISSION) == PackageManager.PERMISSION_GRANTED

private fun enableDeviceTracking(session: Session): Boolean = runCatching {
    if (session.config.deviceTracking != DeviceTrackingMode.DISABLED) return@runCatching true
    val config = Config.Builder(session.config).setDeviceTracking(DeviceTrackingMode.SPATIAL).build()
    session.configure(config) is SessionConfigureSuccess
}.getOrDefault(false)
