package com.aruaru.questhud.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.runtime.Session
import androidx.xr.scenecore.scene

/** The Android XR space the app asks the system for. */
enum class XrSpaceRequest { HOME_SPACE, FULL_SPACE }

/** Home Space may have no 3D content, and a device can report XR before its session is ready. */
internal fun liveSpeechAllowed(hasSession: Boolean, xrDevice: Boolean, spatialContentEnabled: Boolean): Boolean =
    !hasSession && !xrDevice && !spatialContentEnabled

/**
 * Which space [followMode] needs, or null when the app is already there.
 *
 * [HudFollowMode.DEVICE_LOCK] runs as a normal 2D window in Home Space, because the glasses'
 * own Follow mode only works on Home Space windows. The app follow modes need
 * Full Space, where the app can place its own panel after the head pose.
 */
fun xrSpaceRequestFor(followMode: HudFollowMode, inFullSpace: Boolean): XrSpaceRequest? = when (followMode) {
    HudFollowMode.DEVICE_LOCK -> if (inFullSpace) XrSpaceRequest.HOME_SPACE else null
    HudFollowMode.APP_FOLLOW, HudFollowMode.APP_FOLLOW_SMOOTH -> if (inFullSpace) null else XrSpaceRequest.FULL_SPACE
}

/**
 * Moves the app to the space [followMode] needs, at start (with the saved preference) and
 * whenever the setting changes. Deliberately not re-run when the space changes for another
 * reason, so a system-side switch is not fought. Does nothing without an XR session (phones).
 */
@Composable
fun XrSpaceModeEffect(session: Session?, followMode: HudFollowMode) {
    val inFullSpace by rememberUpdatedState(LocalSpatialCapabilities.current.isSpatialUiEnabled)
    LaunchedEffect(session, followMode) {
        if (session == null) return@LaunchedEffect
        when (xrSpaceRequestFor(followMode, inFullSpace)) {
            XrSpaceRequest.HOME_SPACE -> runCatching { session.scene.requestHomeSpace() }
            XrSpaceRequest.FULL_SPACE -> runCatching { session.scene.requestFullSpace() }
            null -> Unit
        }
    }
}
