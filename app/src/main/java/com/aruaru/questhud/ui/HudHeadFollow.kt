package com.aruaru.questhud.ui

import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.spatial.ExperimentalFollowingSubspaceApi
import androidx.xr.compose.spatial.FollowingSubspace
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.FollowBehavior
import androidx.xr.compose.subspace.FollowTarget
import androidx.xr.compose.subspace.SpatialBoxScope
import androidx.xr.runtime.Config
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess

/** Mirrors androidx.xr.runtime.manifest.HEAD_TRACKING; required for DeviceTrackingMode.SPATIAL. */
internal const val HEAD_TRACKING_PERMISSION = "android.permission.HEAD_TRACKING"

enum class HeadFollowStatus {
    /** Waiting for the permission answer or the session configuration. */
    PENDING,
    /** The HUD follows head rotation. */
    FOLLOWING,
    /** Permission denied: the HUD stays fixed in the world where it was opened. */
    PERMISSION_DENIED,
    /** The XR runtime refused device tracking: world-fixed fallback. */
    UNAVAILABLE,
}

class HeadFollowController internal constructor(
    val status: HeadFollowStatus,
    val retry: () -> Unit,
)

/**
 * Hosts spatial HUD content in a head-following subspace when device tracking can be enabled,
 * otherwise in the regular world-fixed [Subspace].
 *
 * Jetpack Compose XR 1.0.0-alpha16 offers [FollowingSubspace] with [FollowTarget.ArDevice].
 * It renders nothing when device tracking is disabled and rejects [FollowBehavior.Tight] for
 * the device target, so we enable [DeviceTrackingMode.SPATIAL] first (needs HEAD_TRACKING) and
 * use the shortest allowed soft follow, [FollowBehavior.MIN_SOFT_DURATION_MS] (100 ms).
 */
@OptIn(ExperimentalFollowingSubspaceApi::class)
@Composable
fun HeadFollowingHudSubspace(
    content: @Composable SpatialBoxScope.(HeadFollowController) -> Unit,
) {
    val context = LocalContext.current
    val session: Session? = LocalSession.current
    var permissionGranted by remember { mutableStateOf(hasHeadTrackingPermission(context)) }
    var permissionAsked by rememberSaveable { mutableStateOf(false) }
    var trackingResult by remember { mutableStateOf<Boolean?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        permissionAsked = true
    }
    LaunchedEffect(Unit) {
        if (!permissionGranted && !permissionAsked) {
            permissionAsked = true
            launcher.launch(HEAD_TRACKING_PERMISSION)
        }
    }
    LaunchedEffect(session, permissionGranted) {
        trackingResult = if (session != null && permissionGranted) enableDeviceTracking(session) else null
    }
    val status = when {
        session == null -> HeadFollowStatus.UNAVAILABLE
        trackingResult == true -> HeadFollowStatus.FOLLOWING
        trackingResult == false -> HeadFollowStatus.UNAVAILABLE
        permissionGranted || !permissionAsked -> HeadFollowStatus.PENDING
        else -> HeadFollowStatus.PERMISSION_DENIED
    }
    val controller = HeadFollowController(status) {
        if (!permissionGranted) launcher.launch(HEAD_TRACKING_PERMISSION)
        else if (session != null) trackingResult = enableDeviceTracking(session)
    }
    if (status == HeadFollowStatus.FOLLOWING && session != null) {
        FollowingSubspace(
            target = FollowTarget.ArDevice(session),
            behavior = FollowBehavior.Soft(FollowBehavior.MIN_SOFT_DURATION_MS),
        ) { content(controller) }
    } else {
        Subspace { content(controller) }
    }
}

private fun hasHeadTrackingPermission(context: Context): Boolean =
    context.checkSelfPermission(HEAD_TRACKING_PERMISSION) == PackageManager.PERMISSION_GRANTED

private fun enableDeviceTracking(session: Session): Boolean = runCatching {
    if (session.config.deviceTracking != DeviceTrackingMode.DISABLED) return@runCatching true
    val config = Config.Builder(session.config).setDeviceTracking(DeviceTrackingMode.SPATIAL).build()
    session.configure(config) is SessionConfigureSuccess
}.getOrDefault(false)
