package com.aruaru.questhud.reader

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.aruaru.questhud.MainActivity
import com.aruaru.questhud.R
import com.aruaru.questhud.ui.AppLocales

class ReaderClipShareActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocales.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val clip = runCatching {
            intent.toReaderClip(sourcePackage = referrer?.host)
        }.onFailure { error ->
            val message = if (intent.type != ReaderClipHandoff.MIME_TYPE) {
                R.string.reader_share_plain_text_only
            } else {
                R.string.reader_share_open_failed
            }
            Toast.makeText(this, getString(message), Toast.LENGTH_LONG).show()
        }.getOrNull()

        if (clip != null) {
            ReaderClipInbox.offer(clip)
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(ACTION_OPEN_PENDING_CLIP)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        finishAndRemoveTask()
    }

    companion object {
        const val ACTION_OPEN_PENDING_CLIP = "com.aruaru.questhud.action.OPEN_PENDING_READER_CLIP"
    }
}
