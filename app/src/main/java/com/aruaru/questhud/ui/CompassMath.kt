package com.aruaru.questhud.ui

internal fun normalizeDegrees(value: Int): Int = ((value % 360) + 360) % 360

internal fun relativeBearingDegrees(headingDegrees: Int, targetDegrees: Int): Int {
    val clockwise = normalizeDegrees(targetDegrees - headingDegrees)
    return if (clockwise > 180) clockwise - 360 else clockwise
}

internal data class CompassTargetMarker(
    val offsetDegrees: Int,
    val turnDirection: Int,
)

internal fun compassTargetMarker(relativeDegrees: Int, halfSpan: Int): CompassTargetMarker = when {
    relativeDegrees < -halfSpan -> CompassTargetMarker(offsetDegrees = -halfSpan, turnDirection = -1)
    relativeDegrees > halfSpan -> CompassTargetMarker(offsetDegrees = halfSpan, turnDirection = 1)
    else -> CompassTargetMarker(offsetDegrees = relativeDegrees, turnDirection = 0)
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

internal data class CompassMark(val bearing: Int, val offsetDegrees: Int, val label: String?) {
    val hasTick: Boolean get() = bearing % 10 == 0
}

/** Diagonal directions get labels between ticks. At shared bearings the direction takes precedence. */
internal fun compassMarks(heading: Int, halfSpan: Int): List<CompassMark> = buildList {
    val center = normalizeDegrees(heading)
    for (angle in center - halfSpan..center + halfSpan) {
        if (angle % 10 != 0 && angle % 45 != 0) continue
        val bearing = normalizeDegrees(angle)
        val label = compassLabel(bearing) ?: if (bearing % 30 == 0) bearing.toString() else null
        add(CompassMark(bearing, angle - center, label))
    }
}

/** Shared horizontal scale in dp. The closest two labels (e.g. 30 and NE) are 15° apart. */
internal class CompassTrack(width: Float, halfSpan: Int) {
    private val center = width / 2f
    private val inset = minOf(38f, width / 8f)
    private val perDegree = (center - inset) / halfSpan
    val labelWidth = minOf(inset * 2f, perDegree * 15f) * 0.9f

    fun x(offsetDegrees: Int): Float = center + offsetDegrees * perDegree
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

internal data class MiniMapPoint(val x: Float, val y: Float)

/**
 * Marker offset from the centre of a square minimap (screen axes, +y down). The distance is a
 * fraction of the reach to the square's edge in that direction, so markers can use the corners
 * yet always stay [marginPx] inside the frame.
 */
internal fun squareMiniMapMarker(
    relativeDegrees: Int,
    distanceMeters: Int,
    rangeMeters: Int,
    halfSize: Float,
    marginPx: Float,
): MiniMapPoint {
    val angle = Math.toRadians((relativeDegrees - 90).toDouble())
    val dx = kotlin.math.cos(angle)
    val dy = kotlin.math.sin(angle)
    val edgeReach = halfSize / maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)).toFloat()
    val ratio = (distanceMeters.toFloat() / rangeMeters.coerceAtLeast(1)).coerceIn(0.24f, 0.88f)
    val reach = edgeReach * ratio
    val limit = (halfSize - marginPx).coerceAtLeast(0f)
    return MiniMapPoint(
        (dx * reach).toFloat().coerceIn(-limit, limit),
        (dy * reach).toFloat().coerceIn(-limit, limit),
    )
}

/**
 * Where a direction [relativeDegrees] (0 = straight ahead/up, clockwise) meets a square minimap,
 * [insetPx] inside its edge, as an offset from the centre (screen axes, +y down). The heading-up
 * minimap uses it to place the "N" label where north actually is.
 */
internal fun squareEdgePoint(relativeDegrees: Int, halfSize: Float, insetPx: Float): MiniMapPoint {
    val angle = Math.toRadians((relativeDegrees - 90).toDouble())
    val dx = kotlin.math.cos(angle)
    val dy = kotlin.math.sin(angle)
    val reach = (halfSize - insetPx).coerceAtLeast(0f) / maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)).toFloat()
    return MiniMapPoint((dx * reach).toFloat(), (dy * reach).toFloat())
}

/** Heading-up minimap: north sits at the bearing of 0° relative to where the user faces. */
internal fun miniMapNorthPoint(headingDegrees: Int, halfSize: Float, insetPx: Float): MiniMapPoint =
    squareEdgePoint(relativeBearingDegrees(headingDegrees, 0), halfSize, insetPx)
