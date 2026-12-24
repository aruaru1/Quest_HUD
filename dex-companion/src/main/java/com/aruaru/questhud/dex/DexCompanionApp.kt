package com.aruaru.questhud.dex

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aruaru.questhud.reader.ReaderClip

private val Ink = Color(0xFF071310)
private val Panel = Color(0xFF10251F)
private val Mint = Color(0xFF70F7C2)
private val Gold = Color(0xFFFFD166)
private val Muted = Color(0xFF9BB8AE)

@Composable
fun DexCompanionApp(
    incomingDraft: ClipDraft,
    onSend: (ClipDraft) -> String?,
) {
    MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme(primary = Mint)) {
        // Above the width check: resizing the window switches the layout and must keep the edits.
        val draft = remember(incomingDraft) { mutableStateOf(incomingDraft) }
        val errorMessage = remember(incomingDraft) { mutableStateOf<String?>(null) }
        Surface(color = Ink, modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 840.dp
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        IntroPanel(Modifier.weight(0.8f).fillMaxHeight())
                        DraftPanel(draft, errorMessage, onSend, Modifier.weight(1.2f).fillMaxHeight())
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        IntroPanel(Modifier.fillMaxWidth())
                        DraftPanel(draft, errorMessage, onSend, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroPanel(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0xFF0B1B16), RoundedCornerShape(28.dp))
            .padding(28.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(stringResource(R.string.dex_bridge_title), color = Mint, fontSize = 11.sp, letterSpacing = 2.4.sp)
            Text(
                stringResource(
                    if (BuildConfig.DEBUG) R.string.app_name_with_version_debug else R.string.app_name_with_version,
                    BuildConfig.VERSION_NAME,
                ),
                color = Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp).testTag("dex_app_version"),
            )
            Text(
                stringResource(R.string.dex_steps),
                color = Color.White,
                fontSize = 38.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 22.dp),
            )
            Text(
                stringResource(R.string.dex_intro),
                color = Muted,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                modifier = Modifier.padding(top = 20.dp),
            )
        }
        Text(
            stringResource(R.string.dex_privacy),
            color = Gold,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(top = 28.dp),
        )
    }
}

@Composable
private fun DraftPanel(
    draftState: MutableState<ClipDraft>,
    errorState: MutableState<String?>,
    onSend: (ClipDraft) -> String?,
    modifier: Modifier = Modifier,
) {
    var draft by draftState
    var errorMessage by errorState
    val (title, sourceUrl, selectedText) = draft
    val sendFocusRequester = remember { FocusRequester() }
    val sendDescription = stringResource(R.string.dex_send_description)

    Column(
        modifier = modifier
            .background(Panel, RoundedCornerShape(28.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.dex_review_title), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.dex_review_hint), color = Muted, fontSize = 12.sp)

        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= ReaderClip.MAX_TITLE_LENGTH) draft = draft.copy(title = it) },
            label = { Text(stringResource(R.string.dex_source_title)) },
            supportingText = { Text("${title.length} / ${ReaderClip.MAX_TITLE_LENGTH}") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = sourceUrl,
            onValueChange = { if (it.length <= ReaderClip.MAX_URL_LENGTH) draft = draft.copy(sourceUrl = it) },
            label = { Text(stringResource(R.string.dex_source_url)) },
            supportingText = { Text(stringResource(R.string.dex_http_only)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = selectedText,
            onValueChange = { if (it.length <= ReaderClip.MAX_TEXT_LENGTH) draft = draft.copy(selectedText = it) },
            label = { Text(stringResource(R.string.dex_selected_text)) },
            supportingText = { Text("${selectedText.length} / ${ReaderClip.MAX_TEXT_LENGTH}") },
            minLines = 7,
            maxLines = 12,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 360.dp)
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Tab && event.type == KeyEventType.KeyDown) {
                        sendFocusRequester.requestFocus()
                        true
                    } else {
                        false
                    }
                },
        )

        errorMessage?.let {
            Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp)
        }
        Button(
            onClick = {
                errorMessage = onSend(draft)
            },
            enabled = selectedText.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Mint,
                contentColor = Ink,
                disabledContainerColor = Muted.copy(alpha = 0.3f),
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .focusRequester(sendFocusRequester)
                .semantics { contentDescription = sendDescription },
        ) {
            Text(stringResource(R.string.dex_send), fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        }
    }
}
