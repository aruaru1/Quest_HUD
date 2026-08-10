package com.aruaru.questhud.reader

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ReaderStore(initialState: ReaderState = ReaderState()) {
    private val mutableState = MutableStateFlow(initialState)
    val state: StateFlow<ReaderState> = mutableState.asStateFlow()

    fun drag(deltaX: Float, deltaY: Float) {
        mutableState.update { it.dragged(deltaX, deltaY) }
    }

    fun advance(delta: Float) {
        mutableState.update { it.advanced(delta) }
    }

    fun adjustDepth(delta: Float) {
        mutableState.update { it.adjustedDepth(delta) }
    }

    fun adjustFontScale(multiplier: Float) {
        mutableState.update { it.adjustedFontScale(multiplier) }
    }

    fun togglePlaying() {
        mutableState.update { it.copy(playing = !it.playing) }
    }

    fun setMode(mode: ReaderMode) {
        mutableState.update { it.copy(mode = mode) }
    }
}
