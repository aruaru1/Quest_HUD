package com.aruaru.questhud.ui

internal fun normalizeDegrees(value: Int): Int = ((value % 360) + 360) % 360

internal fun relativeBearingDegrees(headingDegrees: Int, targetDegrees: Int): Int {
    val clockwise = normalizeDegrees(targetDegrees - headingDegrees)
    return if (clockwise > 180) clockwise - 360 else clockwise
}

internal fun compassLabel(degrees: Int): String? = when (normalizeDegrees(degrees)) {
    0 -> "N"
    45 -> "NE"
    90 -> "E"
    135 -> "SE"
    180 -> "S"
    225 -> "SW"
    270 -> "W"
    315 -> "NW"
    else -> null
}

internal fun drawerExpandedAfterDrag(
    isLeftDrawer: Boolean,
    isExpanded: Boolean,
    dragDistance: Float,
    threshold: Float = 36f,
): Boolean {
    val inwardDistance = dragDistance * if (isLeftDrawer) 1f else -1f
    return when {
        inwardDistance > threshold -> true
        inwardDistance < -threshold -> false
        else -> isExpanded
    }
}
