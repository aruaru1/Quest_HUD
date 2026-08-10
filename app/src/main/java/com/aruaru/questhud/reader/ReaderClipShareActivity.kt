package com.aruaru.questhud.reader

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.aruaru.questhud.MainActivity

class ReaderClipShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val clip = runCatching {
            intent.toReaderClip(sourcePackage = referrer?.host)
        }.onFailure { error ->
            Toast.makeText(this, error.message ?: "Unable to open shared text", Toast.LENGTH_LONG).show()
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
