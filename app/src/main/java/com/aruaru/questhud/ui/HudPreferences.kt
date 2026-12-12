package com.aruaru.questhud.ui

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HudSide { LEFT, RIGHT }

/**
 * How the spatial HUD stays in view. A HUD fixed in the room misses the point of the app, so
 * [APP_FOLLOW] is the default.
 * [DEVICE_LOCK]: the app does not move the HUD; the system's Follow mode (header bar app icon,
 * Home Space only) can hold it to the view without app-side lag.
 * [APP_FOLLOW]: the app puts the HUD on the latest head pose every frame, without easing.
 * [APP_FOLLOW_SMOOTH]: the same, eased, so it trails a little but hides small head movements.
 * [APP_FOLLOW_PREDICT], [APP_FOLLOW_PREDICT_MORE]: the app makes up for the age of the head pose
 * (see [HeadPosePredictor]) and aims [predictionLeadMillis] further ahead for the display delay.
 * The right lead is not known for XREAL Aura, so both are there to compare on the glasses.
 */
enum class HudFollowMode(val predictionLeadMillis: Int? = null) {
    DEVICE_LOCK,
    APP_FOLLOW,
    APP_FOLLOW_SMOOTH,
    APP_FOLLOW_PREDICT(predictionLeadMillis = 10),
    APP_FOLLOW_PREDICT_MORE(predictionLeadMillis = 30),
}

/**
 * Display-only HUD preferences. Scale is stored in tenths so that repeated −/+ steps never
 * accumulate floating point drift (0.6 … 1.8 in 0.1 steps).
 */
data class HudSettings(
    val scaleTenths: Int = HudScale.DEFAULT_TENTHS,
    val railSide: HudSide = HudSide.LEFT,
    val minimapCorner: HudSide = HudSide.LEFT,
    val followMode: HudFollowMode = HudFollowMode.APP_FOLLOW,
    /** Keeps the compass and the mini map as they are until the head stops turning. */
    val holdCompassWhileTurning: Boolean = false,
) {
    val scale: Float get() = scaleTenths / 10f
    val scheduleSide: HudSide get() = if (railSide == HudSide.LEFT) HudSide.RIGHT else HudSide.LEFT
}

object HudScale {
    const val MIN_TENTHS = 6
    const val MAX_TENTHS = 18
    const val DEFAULT_TENTHS = 10

    fun clampTenths(tenths: Int): Int = tenths.coerceIn(MIN_TENTHS, MAX_TENTHS)

    /** One 0.1 step up (direction > 0) or down (direction < 0), clamped to the range. */
    fun step(tenths: Int, direction: Int): Int = clampTenths(clampTenths(tenths) + direction.coerceIn(-1, 1))

    fun label(tenths: Int): String {
        val clamped = clampTenths(tenths)
        return "${clamped / 10}.${clamped % 10}×"
    }
}

/**
 * Largest HUD scale (tenths) that still fits the view when the app positions the HUD itself.
 *
 * App follow centers the spatial panel on the view. The visible extent at the panel's distance is
 * taken as [visibleWidthDp] × [visibleHeightDp]; the panel (and the gear in its corner) fits
 * while panelSize × scale stays inside it. The defaults model the 1.0× panel as the size that was
 * confirmed in view on XREAL Aura.
 */
fun maxFittingScaleTenths(
    panelWidthDp: Float = SpatialHudGeometry.PANEL_WIDTH_DP * SpatialHudGeometry.BASE_SCALE,
    panelHeightDp: Float = SpatialHudGeometry.PANEL_HEIGHT_DP * SpatialHudGeometry.BASE_SCALE,
    visibleWidthDp: Float = SpatialHudGeometry.VISIBLE_WIDTH_DP,
    visibleHeightDp: Float = SpatialHudGeometry.VISIBLE_HEIGHT_DP,
): Int {
    if (panelWidthDp <= 0f || panelHeightDp <= 0f) return HudScale.MIN_TENTHS
    val fit = minOf(visibleWidthDp / panelWidthDp, visibleHeightDp / panelHeightDp)
    // Round down to the next tenth (with a little tolerance for float error).
    return HudScale.clampTenths(kotlin.math.floor(fit * 10f + 1e-3f).toInt())
}

/** Layout size of the spatial HUD panel and the assumed visible extent at its distance (dp). */
object SpatialHudGeometry {
    const val PANEL_WIDTH_DP = 1240f
    const val PANEL_HEIGHT_DP = 760f
    const val VISIBLE_WIDTH_DP = 980f
    const val VISIBLE_HEIGHT_DP = 600f

    /**
     * What the user's 1.0× means in space. On XREAL Aura 0.7 of the layout size looked slightly
     * small and at 0.8 the edges were cut off.
     */
    const val BASE_SCALE = 0.75f

    /** The glasses blur toward the corners, so the HUD stays inside a rectangle rounded by this. */
    const val CORNER_RADIUS_DP = 220f
}

/** How far in from the side an element must start when it is [edgeDistanceDp] from the top or bottom. */
internal fun roundedCornerInsetDp(edgeDistanceDp: Float, radiusDp: Float = SpatialHudGeometry.CORNER_RADIUS_DP): Float {
    val up = (radiusDp - edgeDistanceDp).coerceIn(0f, radiusDp)
    return radiusDp - kotlin.math.sqrt(radiusDp * radiusDp - up * up)
}

/**
 * Scale actually used for drawing. The saved value is kept as chosen; only App follow in Full
 * Space (where the app places the HUD in front of the user) is limited to what fits the view.
 */
fun effectiveHudScaleTenths(settings: HudSettings, inFullSpace: Boolean): Int {
    val saved = HudScale.clampTenths(settings.scaleTenths)
    return if (settings.followMode != HudFollowMode.DEVICE_LOCK && inFullSpace) {
        minOf(saved, maxFittingScaleTenths())
    } else {
        saved
    }
}

/** Escape hatch (long press on the gear): normal size, locked to the view, other choices kept. */
fun resetHudView(settings: HudSettings): HudSettings =
    settings.copy(scaleTenths = HudScale.DEFAULT_TENTHS, followMode = HudFollowMode.APP_FOLLOW)

/**
 * The trial modes have not run on the glasses yet. If one of them put the HUD out of sight, its
 * settings would be out of reach too, so a restart always comes back to the default.
 */
fun savedFollowMode(mode: HudFollowMode): HudFollowMode =
    if (mode.predictionLeadMillis != null) HudFollowMode.APP_FOLLOW else mode

/** Restores settings from raw stored values, falling back to defaults for anything unknown. */
fun decodeHudSettings(
    scaleTenths: Int?,
    railSide: String?,
    minimapCorner: String?,
    followMode: String? = null,
    holdCompassWhileTurning: Boolean? = null,
): HudSettings {
    val defaults = HudSettings()
    return HudSettings(
        scaleTenths = scaleTenths?.let(HudScale::clampTenths) ?: defaults.scaleTenths,
        railSide = HudSide.entries.firstOrNull { it.name == railSide } ?: defaults.railSide,
        minimapCorner = HudSide.entries.firstOrNull { it.name == minimapCorner } ?: defaults.minimapCorner,
        followMode = HudFollowMode.entries.firstOrNull { it.name == followMode } ?: defaults.followMode,
        holdCompassWhileTurning = holdCompassWhileTurning ?: defaults.holdCompassWhileTurning,
    )
}

/**
 * Small SharedPreferences store for HUD layout choices. Deliberately separate from the
 * versioned local workspace snapshot so UI preferences never touch quest data.
 */
class HudPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val mutableSettings = MutableStateFlow(read())
    val settings: StateFlow<HudSettings> = mutableSettings.asStateFlow()

    fun update(transform: (HudSettings) -> HudSettings) {
        val next = transform(mutableSettings.value).let { it.copy(scaleTenths = HudScale.clampTenths(it.scaleTenths)) }
        if (next == mutableSettings.value) return
        mutableSettings.value = next
        prefs.edit {
            putInt(KEY_SCALE_TENTHS, next.scaleTenths)
            putString(KEY_RAIL_SIDE, next.railSide.name)
            putString(KEY_MINIMAP_CORNER, next.minimapCorner.name)
            putString(KEY_FOLLOW_MODE, savedFollowMode(next.followMode).name)
            putBoolean(KEY_HOLD_COMPASS, next.holdCompassWhileTurning)
        }
    }

    private fun read(): HudSettings = decodeHudSettings(
        scaleTenths = if (prefs.contains(KEY_SCALE_TENTHS)) prefs.getInt(KEY_SCALE_TENTHS, HudScale.DEFAULT_TENTHS) else null,
        railSide = prefs.getString(KEY_RAIL_SIDE, null),
        minimapCorner = prefs.getString(KEY_MINIMAP_CORNER, null),
        followMode = prefs.getString(KEY_FOLLOW_MODE, null),
        holdCompassWhileTurning = prefs.getBoolean(KEY_HOLD_COMPASS, false),
    )

    private companion object {
        const val FILE_NAME = "hud_preferences"
        // "scale_tenths" (up to 0.2.7) was relative to a larger 1.0× in space. It is no longer read.
        const val KEY_SCALE_TENTHS = "hud_scale_tenths"
        const val KEY_RAIL_SIDE = "rail_side"
        const val KEY_MINIMAP_CORNER = "minimap_corner"
        // Up to 0.2.6 "follow_mode" also stored the old device lock default whenever any other
        // setting changed, so it cannot tell a choice from a default. It is no longer read.
        const val KEY_FOLLOW_MODE = "hud_follow_mode"
        const val KEY_HOLD_COMPASS = "hold_compass_while_turning"
    }
}
