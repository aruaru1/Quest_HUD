package com.aruaru.questhud.dex

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.aruaru.questhud.reader.ReaderClipHandoff

class ClipShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val draft = if (intent.action == Intent.ACTION_SEND && intent.type == ReaderClipHandoff.MIME_TYPE) {
            runCatching {
                ClipDraft.fromShare(
                    selectedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT),
                    title = intent.getStringExtra(Intent.EXTRA_SUBJECT),
                    sourceUrl = intent.getStringExtra(ReaderClipHandoff.EXTRA_SOURCE_URL),
                ).also { it.toReaderClip() }
            }.onFailure { error ->
                Toast.makeText(this, error.message ?: getString(R.string.dex_unable_open_shared), Toast.LENGTH_LONG).show()
            }.getOrNull()
        } else {
            Toast.makeText(this, getString(R.string.dex_plain_text_only), Toast.LENGTH_LONG).show()
            null
        }

        if (draft != null) {
            ClipDraftInbox.offer(draft)
            startActivity(
                Intent(this, DexCompanionActivity::class.java)
                    .setAction(ACTION_OPEN_PENDING_DRAFT)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        finishAndRemoveTask()
    }

    companion object {
        const val ACTION_OPEN_PENDING_DRAFT = "com.aruaru.questhud.dex.action.OPEN_PENDING_DRAFT"
    }
}
