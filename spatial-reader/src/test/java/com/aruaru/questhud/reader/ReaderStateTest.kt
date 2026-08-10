package com.aruaru.questhud.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderStateTest {
    @Test
    fun horizontalDragUsesHorizontalAxis() {
        val state = ReaderState(mode = ReaderMode.HORIZONTAL)
        assertEquals(0.6f, state.dragged(100f, 900f).progress, 0.0001f)
    }

    @Test
    fun verticalDragUsesInvertedVerticalAxis() {
        val state = ReaderState(mode = ReaderMode.VERTICAL)
        assertEquals(-0.6f, state.dragged(900f, 100f).progress, 0.0001f)
    }

    @Test
    fun depthAndFontScaleStayInsideComfortBounds() {
        assertEquals(1f, ReaderState().adjustedDepth(10f).depth, 0f)
        assertEquals(0.1f, ReaderState().adjustedDepth(-10f).depth, 0f)
        assertTrue(ReaderState().adjustedFontScale(0.01f).fontScale >= 0.65f)
    }

    @Test
    fun modeCycleWrapsAround() {
        assertEquals(ReaderMode.VERTICAL, ReaderMode.CYLINDER.next())
    }
}
