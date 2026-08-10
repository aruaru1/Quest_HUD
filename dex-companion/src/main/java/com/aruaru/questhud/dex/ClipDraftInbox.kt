package com.aruaru.questhud.dex

object ClipDraftInbox {
    private var pending: ClipDraft? = null

    @Synchronized
    fun offer(draft: ClipDraft) {
        pending = draft
    }

    @Synchronized
    fun take(): ClipDraft? = pending.also { pending = null }
}
