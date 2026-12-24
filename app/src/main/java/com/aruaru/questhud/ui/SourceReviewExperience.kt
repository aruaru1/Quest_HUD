package com.aruaru.questhud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aruaru.questhud.R
import com.aruaru.questhud.conversation.*

private val ReviewInk = Color(0xFF071310)
private val ReviewMint = Color(0xFF70F7C2)
private val ReviewMuted = Color(0xFFADC4BB)

@Composable
fun SourceReviewExperience(
    workspace: SourceReviewWorkspace,
    coordinator: ConversationModeCoordinator,
    speechEnvironment: ConversationSpeechEnvironment = scriptedOnlySpeechEnvironment(),
    liveSpeechEnabled: Boolean = false,
    onClose: () -> Unit,
) {
    MaterialTheme(colorScheme = darkColorScheme(primary = ReviewMint, onPrimary = ReviewInk,
        background = ReviewInk, surface = Color(0xFF183129), onSurface = Color.White)) {
        SourceReviewContent(workspace, coordinator, speechEnvironment, liveSpeechEnabled, onClose)
    }
}

@Composable
private fun SourceReviewContent(
    workspace: SourceReviewWorkspace,
    coordinator: ConversationModeCoordinator,
    speechEnvironment: ConversationSpeechEnvironment,
    liveSpeechEnabled: Boolean,
    onClose: () -> Unit,
) {
    val state by workspace.state.collectAsState()
    var showCapture by remember { mutableStateOf(false) }
    var captureToConfirm by remember { mutableStateOf<ConversationSession?>(null) }
    var editing by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var editText by remember { mutableStateOf("") }
    var candidateText by remember(state.session?.id) { mutableStateOf("") }
    var evidenceId by remember(state.session?.id) { mutableStateOf(state.session?.utterances?.singleOrNull()?.id) }
    var draftInput by remember(workspace) { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var showRecovery by remember { mutableStateOf(false) }
    var showCleanup by remember { mutableStateOf(false) }
    val localQuests by workspace.localQuests.collectAsState()
    var showDeleteAll by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var keepFailed by remember { mutableStateOf(false) }
    val removableCount = remember(state, localQuests) { workspace.removableCompletedCount() }
    val session = state.session
    val locked = state.publishedCount != null
    val available = !state.busy && !state.storageBlocked
    LaunchedEffect(session?.id) { draftInput = null; if (session != null) showCapture = false }
    if (showRecovery) AlertDialog(onDismissRequest = { showRecovery = false },
        title = { Text(stringResource(R.string.source_review_recovery_title)) },
        text = { Text(stringResource(R.string.source_review_recovery_text)) },
        confirmButton = { TextButton(enabled = !state.busy, onClick = { workspace.resetUnreadableStorage(); draftInput = null; showRecovery = false }) { Text(stringResource(R.string.source_review_recovery_confirm)) } },
        dismissButton = { TextButton(onClick = { showRecovery = false }) { Text(stringResource(R.string.source_review_cancel)) } })
    if (showCleanup) AlertDialog(onDismissRequest = { showCleanup = false },
        title = { Text(pluralStringResource(R.plurals.source_review_cleanup_title, removableCount, removableCount)) },
        text = { Text(stringResource(R.string.source_review_cleanup_text)) },
        confirmButton = { TextButton(enabled = available, onClick = { workspace.removeCompletedLocal(); showCleanup = false }) { Text(stringResource(R.string.source_review_cleanup_confirm)) } },
        dismissButton = { TextButton(onClick = { showCleanup = false }) { Text(stringResource(R.string.source_review_cancel)) } })
    if (showNew) AlertDialog(onDismissRequest = { showNew = false },
        title = { Text(stringResource(R.string.source_review_new_title)) },
        text = { Text(stringResource(R.string.source_review_new_text)) },
        confirmButton = { TextButton(enabled = available, onClick = { workspace.startNew(); showNew = false }) { Text(stringResource(R.string.source_review_new_confirm)) } },
        dismissButton = { TextButton(onClick = { showNew = false }) { Text(stringResource(R.string.source_review_cancel)) } })
    if (showDeleteAll) AlertDialog(onDismissRequest = { showDeleteAll = false },
        title = { Text(stringResource(R.string.source_review_delete_all_title)) },
        text = { Text(stringResource(R.string.source_review_delete_all_text)) },
        confirmButton = { TextButton(enabled = available, onClick = { workspace.deleteAllLocal(); draftInput = null; showDeleteAll = false }) { Text(stringResource(R.string.source_review_delete_all_confirm)) } },
        dismissButton = { TextButton(onClick = { showDeleteAll = false }) { Text(stringResource(R.string.source_review_cancel)) } })

    if (showCapture) {
        captureToConfirm?.let { capture ->
            AlertDialog(
                onDismissRequest = { captureToConfirm = null },
                title = { Text(stringResource(R.string.source_review_replace_draft_title)) },
                text = { Text(stringResource(R.string.source_review_replace_draft_text)) },
                confirmButton = { TextButton(enabled = available, onClick = {
                    captureToConfirm = null
                    workspace.reviewCapture(capture, replaceDraft = true)
                }) { Text(stringResource(R.string.source_review_replace_draft_confirm)) } },
                dismissButton = { TextButton(onClick = { captureToConfirm = null }) { Text(stringResource(R.string.source_review_cancel)) } },
            )
        }
        val requestReview: (ConversationSession) -> Unit = { capture ->
            if (workspace.hasInputDraft || !draftInput.isNullOrBlank()) captureToConfirm = capture
            else workspace.reviewCapture(capture)
        }
        ConversationExperience(coordinator, speechEnvironment, liveSpeechEnabled,
            sourceReviewError = state.error?.asString(),
            onSourceReview = if (available) requestReview else null,
            onClose = { showCapture = false })
        return
    }
    fun leave() {
        keepFailed = false
        val unsaved = state.input.isNotBlank() || workspace.hasInputDraft || !draftInput.isNullOrBlank()
        if (session != null && !locked || unsaved) showDiscard = true else onClose()
    }
    BackHandler { leave() }
    if (showDiscard) AlertDialog(
        onDismissRequest = { showDiscard = false },
        title = { Text(stringResource(if (keepFailed) R.string.source_review_discard_unsaved else R.string.source_review_discard_title)) },
        text = {
            val body = if (keepFailed) state.error?.asString() ?: stringResource(R.string.source_review_error_write_failed)
                else stringResource(R.string.source_review_discard_text)
            Text(if (!locked && candidateText.isNotBlank()) body + "\n\n" + stringResource(R.string.source_review_discard_candidate) else body)
        },
        // Leaves only after the latest text is on disk; a failure keeps the editor and its text.
        confirmButton = { TextButton(enabled = !state.busy || workspace.hasInputDraft, modifier = Modifier.testTag("source_keep"), onClick = {
            workspace.keepInput(draftInput ?: state.input) { error ->
                if (error == null) { showDiscard = false; onClose() } else keepFailed = true
            }
        }) { Text(stringResource(if (keepFailed) R.string.source_review_retry_save else R.string.source_review_discard_keep)) } },
        dismissButton = {
            if (keepFailed) TextButton(modifier = Modifier.testTag("source_leave_unsaved"), onClick = { showDiscard = false; onClose() }) { Text(stringResource(R.string.source_review_discard_leave_unsaved)) }
            else TextButton(enabled = available, onClick = { workspace.startNew(); showDiscard = false; onClose() }) { Text(stringResource(R.string.source_review_discard_delete)) }
        },
    )
    editing?.let { selected ->
        val limit = if (selected.first) ConversationSession.MAX_SOURCE_TEXT_LENGTH else ConversationSession.MAX_ACTION_TEXT_LENGTH
        val error = reviewEditError(editText, limit)
        AlertDialog(onDismissRequest = { if (!state.busy) editing = null }, title = { Text(if (selected.first) stringResource(R.string.source_review_edit_source_title) else stringResource(R.string.source_review_edit_action_title)) },
            text = { OutlinedTextField(editText, { editText = it }, isError = error != null || state.error != null,
                supportingText = { (error ?: state.error)?.let { Text(it.asString()) } }, maxLines = 6,
                label = { Text(stringResource(R.string.source_review_edit_hint)) }, modifier = Modifier.testTag("source_edit_field")) },
            confirmButton = { TextButton(enabled = available && error == null, onClick = {
                val onSaved: (UiText?) -> Unit = { if (it == null) editing = null }
                if (selected.first) workspace.editSource(selected.second, editText, onSaved)
                else workspace.editAction(selected.second, editText, onSaved)
            }) { Text(stringResource(R.string.source_review_edit_apply)) } },
            dismissButton = { TextButton(enabled = !state.busy, onClick = { editing = null }) { Text(stringResource(R.string.source_review_cancel)) } })
    }
    if (state.confirmationRevision != null && session != null) {
        val accepted = session.review!!.actionCandidates.filter { it.status == CandidateStatus.ACCEPTED }
        AlertDialog(onDismissRequest = workspace::cancelConfirmation,
            title = { Text(pluralStringResource(R.plurals.source_review_publish_title, accepted.size, accepted.size)) },
            text = { Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                Text(accepted.joinToString("\n") { "• ${it.text}" })
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.source_review_publish_target), fontSize = 13.sp)
            } },
            confirmButton = { TextButton(enabled = available, onClick = workspace::publishConfirmed, modifier = Modifier.testTag("source_publish")) { Text(stringResource(R.string.source_review_publish_confirm)) } },
            dismissButton = { TextButton(onClick = workspace::cancelConfirmation) { Text(stringResource(R.string.source_review_review_again)) } })
    }

    LazyColumn(Modifier.fillMaxSize().background(ReviewInk).padding(horizontal = 22.dp).testTag("source_content"),
        contentPadding = PaddingValues(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(key = "header") {
            Text(stringResource(R.string.source_review_header), color = ReviewMint, fontSize = 12.sp, letterSpacing = 2.sp)
            Text(if (locked) stringResource(R.string.source_review_title_published) else if (session == null) stringResource(R.string.source_review_title_input) else stringResource(R.string.source_review_title_review),
                color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.source_review_privacy_line), color = ReviewMuted, fontSize = 12.sp)
            if (state.busy) Text(stringResource(R.string.source_review_busy), color = ReviewMint, modifier = Modifier.testTag("local_storage_busy"))
            state.error?.let { Text(it.asString(), color = Color(0xFFFFBC9A), modifier = Modifier.testTag("source_error")) }
            if (state.storageBlocked) {
                Button(onClick = workspace::reload, enabled = !state.busy) { Text(stringResource(R.string.source_review_reload)) }
                if (state.storageReadFailed) TextButton(enabled = !state.busy, onClick = { showRecovery = true }) { Text(stringResource(R.string.source_review_reset_unreadable)) }
            }
        }
        if (session == null) {
            item(key = "input") {
                OutlinedTextField(value = draftInput ?: state.input, onValueChange = {
                        if (it.length <= 4000) draftInput = it
                        workspace.input(it)
                    }, enabled = !state.storageBlocked,
                    label = { Text(stringResource(R.string.source_review_input_label)) }, minLines = 4,
                    supportingText = { Text(stringResource(R.string.source_review_input_supporting, (draftInput ?: state.input).length)) },
                    colors = reviewFieldColors(), modifier = Modifier.fillMaxWidth().testTag("source_input"))
                if (!state.busy && (state.error != null || (draftInput != null && draftInput != state.input))) TextButton(enabled = available, onClick = { workspace.input(draftInput ?: state.input, force = true) }) { Text(stringResource(R.string.source_review_retry_save)) }
                Button(onClick = workspace::reviewText, enabled = available && state.error == null && (draftInput == null || draftInput == state.input) && state.input.isNotBlank(), modifier = Modifier.fillMaxWidth().testTag("source_review")) { Text(stringResource(R.string.source_review_review_source)) }
            }
            item(key = "capture") { OutlinedButton(enabled = available, onClick = { showCapture = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.source_review_open_capture)) } }
        } else {
            item(key = "source_heading") { Text(stringResource(R.string.source_review_section_source), color = ReviewMint, fontWeight = FontWeight.Bold) }
            items(session.utterances, key = { it.id }) { utterance ->
                ReviewCard {
                    val speaker = when (utterance.speaker) {
                        Speaker.SELF -> stringResource(R.string.source_review_speaker_self)
                        Speaker.PARTICIPANT -> session.participant.label
                        Speaker.UNKNOWN -> stringResource(R.string.source_review_speaker_unknown)
                    }
                    Text(stringResource(
                        if (utterance.id in session.sourceEditedUtteranceIds) R.string.source_review_utterance_label_edited
                        else R.string.source_review_utterance_label,
                        utterance.sequence + 1, speaker),
                        color = ReviewMuted, fontSize = 12.sp)
                    Text(utterance.transcript, color = Color.White)
                    if (!locked) {
                        TextButton(enabled = available, onClick = { evidenceId = utterance.id }, modifier = Modifier.testTag("source_evidence_${utterance.sequence}")) {
                            Text(if (evidenceId == utterance.id) stringResource(R.string.source_review_evidence_selected) else stringResource(R.string.source_review_evidence_select))
                        }
                        TextButton(enabled = available, onClick = { editing = true to utterance.id; editText = utterance.transcript }) { Text(stringResource(R.string.source_review_edit_source_title)) }
                    }
                }
            }
            if (!locked) item(key = "candidate_input") {
                Text(stringResource(R.string.source_review_section_candidate), color = ReviewMint, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.source_review_candidate_hint), color = ReviewMuted, fontSize = 12.sp)
                val error = reviewEditError(candidateText, ConversationSession.MAX_ACTION_TEXT_LENGTH)
                OutlinedTextField(candidateText, { candidateText = it },
                    isError = candidateText.isNotEmpty() && error != null, maxLines = 6,
                    supportingText = { if (candidateText.isNotEmpty() && error != null) Text(error.asString()) },
                    label = { Text(stringResource(R.string.source_review_candidate_label)) }, colors = reviewFieldColors(), modifier = Modifier.fillMaxWidth().testTag("source_action_input"))
                Button(onClick = {
                        val sent = candidateText
                        workspace.addAction(sent, requireNotNull(evidenceId)) { if (it == null && candidateText == sent) candidateText = "" }
                    },
                    enabled = available && evidenceId != null && error == null && session.review!!.actionCandidates.size < 20,
                    modifier = Modifier.fillMaxWidth().testTag("source_add_candidate")) { Text(stringResource(R.string.source_review_add_candidate)) }
            }
            items(session.review!!.actionCandidates, key = { it.id }) { action ->
                ReviewCard {
                    Text(action.text, color = Color.White, fontWeight = FontWeight.Bold)
                    val evidence = session.utterances.filter { it.id in action.evidenceUtteranceIds }.joinToString("\n") { it.transcript }
                    Text(stringResource(R.string.source_review_evidence, evidence), color = ReviewMuted, fontSize = 12.sp)
                    Text(if (locked) {
                        if (action.status == CandidateStatus.ACCEPTED) stringResource(R.string.source_review_status_locked_accepted) else stringResource(R.string.source_review_status_locked_dismissed)
                    } else when (action.status) {
                        CandidateStatus.SUGGESTED -> stringResource(R.string.source_review_status_suggested)
                        CandidateStatus.ACCEPTED -> stringResource(R.string.source_review_status_accepted)
                        CandidateStatus.DISMISSED -> stringResource(R.string.source_review_status_dismissed)
                    }, color = ReviewMint)
                    if (!locked) {
                        Row {
                            TextButton(enabled = available, onClick = { workspace.decide(action.id, true) }, modifier = Modifier.testTag("source_accept_${action.id}")) { Text(stringResource(R.string.source_review_accept)) }
                            TextButton(enabled = available, onClick = { workspace.decide(action.id, false) }) { Text(stringResource(R.string.source_review_dismiss)) }
                            TextButton(enabled = available, onClick = { editing = false to action.id; editText = action.text }) { Text(stringResource(R.string.source_review_edit)) }
                        }
                    }
                }
            }
            item(key = "publish_actions") {
                if (locked) {
                    Text(pluralStringResource(R.plurals.source_review_published, state.publishedCount ?: 0, state.publishedCount ?: 0), color = ReviewMint, modifier = Modifier.testTag("source_published"))
                    Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.source_review_view_in_quests)) }
                    TextButton(enabled = available, onClick = { showNew = true }) { Text(stringResource(R.string.source_review_new_confirm)) }
                } else {
                    val actions = session.review!!.actionCandidates
                    Button(onClick = workspace::requestConfirmation,
                        enabled = available && actions.any { it.status == CandidateStatus.ACCEPTED } && actions.none { it.status == CandidateStatus.SUGGESTED },
                        modifier = Modifier.fillMaxWidth().testTag("source_confirm")) { Text(stringResource(R.string.source_review_confirm_selected)) }
                    Text(stringResource(R.string.source_review_followup_note), color = ReviewMuted, fontSize = 12.sp)
                }
            }
        }
        item(key = "retention") {
            Text(stringResource(R.string.source_review_retention_count, localQuests.size), color = ReviewMuted, fontSize = 12.sp)
            TextButton(enabled = available && removableCount > 0, onClick = { showCleanup = true }) { Text(stringResource(R.string.source_review_cleanup_button, removableCount)) }
            Text(stringResource(R.string.source_review_retention_note), color = ReviewMuted, fontSize = 12.sp)
            TextButton(enabled = available, onClick = { showDeleteAll = true }) { Text(stringResource(R.string.source_review_delete_all_button)) }
        }
        item(key = "exit") { TextButton(onClick = { leave() }) { Text(stringResource(R.string.source_review_back)) }; Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun ReviewCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF183129), RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
internal fun reviewFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
    focusedLabelColor = ReviewMint, unfocusedLabelColor = ReviewMuted,
    focusedBorderColor = ReviewMint, unfocusedBorderColor = ReviewMuted,
    focusedSupportingTextColor = ReviewMuted, unfocusedSupportingTextColor = ReviewMuted,
)
