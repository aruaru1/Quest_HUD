package com.aruaru.questhud.reader

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Constraints
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SpatialReader(
    state: ReaderState,
    modifier: Modifier = Modifier,
    paragraphs: List<String> = sampleParagraphs,
    backgroundColor: Color = Color.Transparent,
    onAutoAdvance: (Float) -> Unit = {},
) {
    var previousFrame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.playing) {
        previousFrame = 0L
        while (state.playing) {
            withInfiniteAnimationFrameMillis { frameTime ->
                if (previousFrame != 0L) {
                    val seconds = (frameTime - previousFrame).coerceAtMost(50L) / 1000f
                    onAutoAdvance(seconds * 0.14f)
                }
                previousFrame = frameTime
            }
        }
    }

    val textMeasurer = rememberTextMeasurer()
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) {
        when (state.mode) {
            ReaderMode.VERTICAL -> drawVertical(state, paragraphs, textMeasurer)
            ReaderMode.HORIZONTAL -> drawHorizontal(state, paragraphs, textMeasurer)
            ReaderMode.DEPTH -> drawDepth(state, paragraphs, textMeasurer)
            ReaderMode.CYLINDER -> drawCylinder(state, paragraphs, textMeasurer)
        }
    }
}

@Composable
fun ReaderTouchSurface(
    onDrag: (Float, Float) -> Unit,
    onZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) onZoom(zoom)
                }
            },
    )
}

private fun DrawScope.drawVertical(state: ReaderState, paragraphs: List<String>, measurer: TextMeasurer) {
    val spacing = size.height * 0.19f
    val base = size.height * 0.5f + state.progress * spacing
    paragraphs.forEachIndexed { index, text ->
        val y = base + (index - paragraphs.lastIndex / 2f) * spacing
        val distance = abs(y - size.height * 0.5f) / spacing
        drawParagraph(
            text,
            Offset(size.width * 0.5f, y),
            (1f - distance * 0.08f).coerceAtLeast(0.72f) * state.fontScale,
            (1f - distance * 0.2f).coerceIn(0.12f, 1f),
            measurer,
        )
    }
}

private fun DrawScope.drawHorizontal(state: ReaderState, paragraphs: List<String>, measurer: TextMeasurer) {
    val spacing = size.width * 0.72f
    val base = size.width * 0.5f + state.progress * spacing
    paragraphs.forEachIndexed { index, text ->
        val x = base + (index - paragraphs.lastIndex / 2f) * spacing
        val distance = abs(x - size.width * 0.5f) / spacing
        drawParagraph(
            text,
            Offset(x, size.height * 0.5f),
            (1f - distance * 0.16f).coerceAtLeast(0.64f) * state.fontScale,
            (1f - distance * 0.34f).coerceIn(0.08f, 1f),
            measurer,
        )
    }
}

private fun DrawScope.drawDepth(state: ReaderState, paragraphs: List<String>, measurer: TextMeasurer) {
    paragraphs.forEachIndexed { index, text ->
        val relative = index - paragraphs.lastIndex / 2f + state.progress
        val depth = relative * state.depth
        val perspective = (1f / (1f + abs(depth) * 0.38f)).coerceIn(0.46f, 1f)
        drawParagraph(
            text,
            Offset(
                size.width * 0.5f + sin(relative * 0.5f) * size.width * 0.045f,
                size.height * 0.5f + relative * size.height * 0.115f,
            ),
            perspective * state.fontScale,
            (1f - abs(relative) * 0.15f).coerceIn(0.1f, 1f),
            measurer,
        )
    }
}

private fun DrawScope.drawCylinder(state: ReaderState, paragraphs: List<String>, measurer: TextMeasurer) {
    val itemAngle = (2 * PI / paragraphs.size).toFloat()
    paragraphs.forEachIndexed { index, text ->
        val angle = index * itemAngle + state.progress
        val z = cos(angle)
        drawParagraph(
            text,
            Offset(
                size.width * 0.5f + sin(angle) * size.width * 0.37f,
                size.height * 0.5f + sin(angle * 0.5f) * size.height * 0.08f,
            ),
            (0.62f + (z + 1f) * 0.19f) * state.fontScale,
            (0.18f + (z + 1f) * 0.4f).coerceIn(0.12f, 1f),
            measurer,
        )
    }
}

private fun DrawScope.drawParagraph(
    text: String,
    center: Offset,
    scale: Float,
    alpha: Float,
    measurer: TextMeasurer,
) {
    val layout = measurer.measure(
        text = text,
        style = TextStyle(
            color = Color.White.copy(alpha = alpha),
            fontSize = 29.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
        ),
        constraints = Constraints(maxWidth = (size.width * 0.68f).toInt().coerceAtLeast(1)),
    )
    withTransform({
        translate(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f)
        scale(scale, scale, pivot = Offset.Zero)
    }) {
        drawText(layout)
    }
}
