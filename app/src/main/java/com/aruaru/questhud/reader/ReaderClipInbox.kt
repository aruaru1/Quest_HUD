package com.aruaru.questhud.reader

object ReaderClipInbox {
    private var pending: ReaderClip? = null

    @Synchronized
    fun offer(clip: ReaderClip) {
        pending = clip
    }

    @Synchronized
    fun take(): ReaderClip? = pending.also { pending = null }
}
