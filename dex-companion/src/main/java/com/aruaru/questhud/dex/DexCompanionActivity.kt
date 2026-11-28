package com.aruaru.questhud.dex

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class DexCompanionActivity : ComponentActivity() {
    private var incomingDraft by mutableStateOf(ClipDraft())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receiveShare(intent)
        setContent {
            DexCompanionApp(
                incomingDraft = incomingDraft,
                onSend = ::sendToQuestHud,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveShare(intent)
    }

    private fun receiveShare(incomingIntent: Intent) {
        if (incomingIntent.action == ClipShareActivity.ACTION_OPEN_PENDING_DRAFT) {
            ClipDraftInbox.take()?.let { incomingDraft = it }
        }
    }

    private fun sendToQuestHud(draft: ClipDraft): String? = runCatching {
        val clip = draft.toReaderClip()
        startActivity(clip.toQuestHudHandoffIntent())
    }.exceptionOrNull()?.let { error ->
        when (error) {
            is ActivityNotFoundException -> getString(R.string.dex_app_not_installed)
            else -> error.message ?: getString(R.string.dex_send_failed)
        }
    }
}
