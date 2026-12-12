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
 */
enum class HudFollowMode { DEVICE_LOCK, APP_FOLLOW, APP_FOLLOW_SMOOTH }

/**
 * Display-only HUD preferences. Scale is stored in tenths so that repeated −/+ steps never
 * accumulate floating point drift (0.6 … 1.8 in 0.1 steps).
 */
data class HudSettings(
    val scaleTenths: Int = HudScale.DEFAULT_TENTHS,
    val railSide: HudSide = HudSide.LEFT,
    val minimapCorner: HudSide = HudSide.LEFT,
    val followMode: HudFollowMode = HudFollowMode.APP_FOLLOW,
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
 * confirmed in view on the glasses (1.4× pushed the gear out of view).
 */
fun maxFittingScaleTenths(
    panelWidthDp: Float = SpatialHudGeometry.PANEL_WIDTH_DP,
    panelHeightDp: Float = SpatialHudGeometry.PANEL_HEIGHT_DP,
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
    const val VISIBLE_WIDTH_DP = 1300f
    const val VISIBLE_HEIGHT_DP = 800f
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

/** Restores settings from raw stored values, falling back to defaults for anything unknown. */
fun decodeHudSettings(
    scaleTenths: Int?,
    railSide: String?,
    minimapCorner: String?,
    followMode: String? = null,
): HudSettings {
    val defaults = HudSettings()
    return HudSettings(
        scaleTenths = scaleTenths?.let(HudScale::clampTenths) ?: defaults.scaleTenths,
        railSide = HudSide.entries.firstOrNull { it.name == railSide } ?: defaults.railSide,
        minimapCorner = HudSide.entries.firstOrNull { it.name == minimapCorner } ?: defaults.minimapCorner,
        followMode = HudFollowMode.entries.firstOrNull { it.name == followMode } ?: defaults.followMode,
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
            putString(KEY_FOLLOW_MODE, next.followMode.name)
        }
    }

    private fun read(): HudSettings = decodeHudSettings(
        scaleTenths = if (prefs.contains(KEY_SCALE_TENTHS)) prefs.getInt(KEY_SCALE_TENTHS, HudScale.DEFAULT_TENTHS) else null,
        railSide = prefs.getString(KEY_RAIL_SIDE, null),
        minimapCorner = prefs.getString(KEY_MINIMAP_CORNER, null),
        followMode = prefs.getString(KEY_FOLLOW_MODE, null),
    )

    private companion object {
        const val FILE_NAME = "hud_preferences"
        const val KEY_SCALE_TENTHS = "scale_tenths"
        const val KEY_RAIL_SIDE = "rail_side"
        const val KEY_MINIMAP_CORNER = "minimap_corner"
        // Up to 0.2.6 "follow_mode" also stored the old device lock default whenever any other
        // setting changed, so it cannot tell a choice from a default. It is no longer read.
        const val KEY_FOLLOW_MODE = "hud_follow_mode"
    }
}
