package com.aruaru.questhud.ui

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HudSide { LEFT, RIGHT }

/**
 * How the spatial HUD stays in view.
 * [DEVICE_LOCK]: the app does not move the HUD; the device's own display lock (e.g. XREAL's
 * screen lock button) can hold it to the view in the compositor without app-side lag.
 * [APP_FOLLOW]: the app re-positions the HUD from the head pose (smoothed, some lag).
 */
enum class HudFollowMode { DEVICE_LOCK, APP_FOLLOW }

/**
 * Display-only HUD preferences. Scale is stored in tenths so that repeated −/+ steps never
 * accumulate floating point drift (0.6 … 1.8 in 0.1 steps).
 */
data class HudSettings(
    val scaleTenths: Int = HudScale.DEFAULT_TENTHS,
    val railSide: HudSide = HudSide.LEFT,
    val minimapCorner: HudSide = HudSide.LEFT,
    val followMode: HudFollowMode = HudFollowMode.DEVICE_LOCK,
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
        const val KEY_FOLLOW_MODE = "follow_mode"
    }
}
