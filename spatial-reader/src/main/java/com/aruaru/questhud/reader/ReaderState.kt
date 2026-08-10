package com.aruaru.questhud.reader

import kotlin.math.max

data class ReaderState(
    val mode: ReaderMode = ReaderMode.DEPTH,
    val progress: Float = 0f,
    val depth: Float = 0.55f,
    val playing: Boolean = true,
    val fontScale: Float = 1f,
) {
    fun advanced(delta: Float): ReaderState = copy(progress = progress + delta)

    fun dragged(deltaX: Float, deltaY: Float): ReaderState {
        val primaryDelta = when (mode) {
            ReaderMode.HORIZONTAL, ReaderMode.CYLINDER -> deltaX
            ReaderMode.VERTICAL, ReaderMode.DEPTH -> -deltaY
        }
        return copy(progress = progress + primaryDelta * 0.006f)
    }

    fun adjustedDepth(delta: Float): ReaderState = copy(
        depth = (depth + delta).coerceIn(0.1f, 1f),
    )

    fun adjustedFontScale(multiplier: Float): ReaderState = copy(
        fontScale = max(0.65f, (fontScale * multiplier).coerceAtMost(1.8f)),
    )
}
