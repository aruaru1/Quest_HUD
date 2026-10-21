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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var editing by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var editText by remember { mutableStateOf("") }
    var candidateText by remember { mutableStateOf("") }
    var evidenceId by remember(state.session?.id) { mutableStateOf(state.session?.utterances?.singleOrNull()?.id) }
    var showDiscard by remember { mutableStateOf(false) }
    val session = state.session
    val locked = state.publishedCount != null

    if (showCapture) {
        ConversationExperience(coordinator, speechEnvironment, liveSpeechEnabled,
            sourceReviewError = state.error,
            onSourceReview = { workspace.reviewCapture(it); showCapture = workspace.state.value.session == null },
            onClose = { showCapture = false })
        return
    }
    fun leave() {
        if (session != null && !locked || state.input.isNotBlank()) showDiscard = true else onClose()
    }
    BackHandler { leave() }
    if (showDiscard) AlertDialog(
        onDismissRequest = { showDiscard = false },
        title = { Text("검토를 유지할까요?") },
        text = { Text("Quest로 돌아가도 검토를 유지합니다. 앱 화면을 완전히 닫거나 앱이 종료되면 삭제됩니다. 지금 삭제하면 되돌릴 수 없습니다.") },
        confirmButton = { TextButton(onClick = { showDiscard = false; onClose() }) { Text("유지하고 Quest로") } },
        dismissButton = { TextButton(onClick = { workspace.startNew(); showDiscard = false; onClose() }) { Text("삭제하고 나가기") } },
    )
    editing?.let { selected ->
        AlertDialog(onDismissRequest = { editing = null }, title = { Text(if (selected.first) "원문 수정" else "할 일 수정") },
            text = { OutlinedTextField(editText, { if (it.length <= if (selected.first) 4000 else 200) editText = it },
                label = { Text("수정하면 승인 내용을 다시 확인합니다") }, modifier = Modifier.testTag("source_edit_field")) },
            confirmButton = { TextButton(enabled = editText.isNotBlank(), onClick = {
                if (selected.first) workspace.editSource(selected.second, editText) else workspace.editAction(selected.second, editText)
                editing = null
            }) { Text("수정 적용") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("취소") } })
    }
    if (state.confirmationRevision != null && session != null) {
        val accepted = session.review!!.actionCandidates.filter { it.status == CandidateStatus.ACCEPTED }
        AlertDialog(onDismissRequest = workspace::cancelConfirmation,
            title = { Text("${accepted.size}개를 Quest에 추가할까요?") },
            text = { Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                Text(accepted.joinToString("\n") { "• ${it.text}" })
                Spacer(Modifier.height(12.dp))
                Text("대상: 이 앱의 로컬 Quest\nGoogle에 전송하지 않습니다. 앱 화면을 완전히 닫거나 앱이 종료되면 삭제됩니다.", fontSize = 13.sp)
            } },
            confirmButton = { TextButton(onClick = workspace::publishConfirmed, modifier = Modifier.testTag("source_publish")) { Text("Quest에 추가") } },
            dismissButton = { TextButton(onClick = workspace::cancelConfirmation) { Text("다시 검토") } })
    }

    LazyColumn(Modifier.fillMaxSize().background(ReviewInk).padding(horizontal = 22.dp).testTag("source_content"),
        contentPadding = PaddingValues(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("SOURCE → QUEST", color = ReviewMint, fontSize = 12.sp, letterSpacing = 2.sp)
            Text(if (locked) "검토한 할 일을 추가했습니다" else if (session == null) "내 원문에서 할 일 만들기" else "원문을 확인하고 할 일을 고르세요",
                color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("마이크 꺼짐 · 자동 번역·추출 없음 · 기기 메모리에만 보관", color = ReviewMuted, fontSize = 12.sp)
        }
        state.error?.let { item { Text(it, color = Color(0xFFFFBC9A), modifier = Modifier.testTag("source_error")) } }
        if (session == null) {
            item {
                OutlinedTextField(value = state.input, onValueChange = workspace::input,
                    label = { Text("메모 또는 대화 원문") }, minLines = 4,
                    supportingText = { Text("${state.input.length}/4000 · 회전 시 유지. 앱 화면을 완전히 닫거나 앱이 종료되면 삭제") },
                    colors = reviewFieldColors(), modifier = Modifier.fillMaxWidth().testTag("source_input"))
                Button(onClick = workspace::reviewText, enabled = state.input.isNotBlank(), modifier = Modifier.fillMaxWidth().testTag("source_review")) { Text("원문 검토") }
            }
            item { OutlinedButton(onClick = { showCapture = true }, modifier = Modifier.fillMaxWidth()) { Text("음성 미리보기 / 예제 열기") } }
        } else {
            item { Text("1  원문과 근거", color = ReviewMint, fontWeight = FontWeight.Bold) }
            items(session.utterances, key = { it.id }) { utterance ->
                ReviewCard {
                    Text("원문 ${utterance.sequence + 1} · " + when (utterance.speaker) {
                        Speaker.SELF -> "나"
                        Speaker.PARTICIPANT -> session.participant.label
                        Speaker.UNKNOWN -> "화자 미지정"
                    } +
                        if (utterance.id in session.sourceEditedUtteranceIds) " · 사용자 수정" else "",
                        color = ReviewMuted, fontSize = 12.sp)
                    Text(utterance.transcript, color = Color.White)
                    if (!locked) {
                        TextButton(onClick = { evidenceId = utterance.id }, modifier = Modifier.testTag("source_evidence_${utterance.sequence}")) {
                            Text(if (evidenceId == utterance.id) "✓ 선택한 근거" else "이 원문을 근거로 선택")
                        }
                        TextButton(onClick = { editing = true to utterance.id; editText = utterance.transcript }) { Text("원문 수정") }
                    }
                }
            }
            if (!locked) item {
                Text("2  할 일 직접 작성", color = ReviewMint, fontWeight = FontWeight.Bold)
                Text("원문 근거를 하나 선택하세요. 자동으로 내용을 추측하지 않습니다.", color = ReviewMuted, fontSize = 12.sp)
                OutlinedTextField(candidateText, { if (it.length <= 200) candidateText = it },
                    label = { Text("할 일 제목") }, colors = reviewFieldColors(), modifier = Modifier.fillMaxWidth().testTag("source_action_input"))
                Button(onClick = { workspace.addAction(candidateText, requireNotNull(evidenceId)); candidateText = "" },
                    enabled = evidenceId != null && candidateText.isNotBlank() && session.review!!.actionCandidates.size < 20,
                    modifier = Modifier.fillMaxWidth().testTag("source_add_candidate")) { Text("검토 후보로 추가") }
            }
            items(session.review!!.actionCandidates, key = { it.id }) { action ->
                ReviewCard {
                    Text(action.text, color = Color.White, fontWeight = FontWeight.Bold)
                    val evidence = session.utterances.filter { it.id in action.evidenceUtteranceIds }.joinToString("\n") { it.transcript }
                    Text("근거: $evidence", color = ReviewMuted, fontSize = 12.sp)
                    Text(if (locked) {
                        if (action.status == CandidateStatus.ACCEPTED) "로컬 Quest · 검토 잠김" else "제외됨 · 등록하지 않음"
                    } else when (action.status) {
                        CandidateStatus.SUGGESTED -> "결정 필요"
                        CandidateStatus.ACCEPTED -> "로컬 Quest로 선택됨"
                        CandidateStatus.DISMISSED -> "제외됨"
                    }, color = ReviewMint)
                    if (!locked) {
                        Row {
                            TextButton(onClick = { workspace.decide(action.id, true) }, modifier = Modifier.testTag("source_accept_${action.id}")) { Text("선택") }
                            TextButton(onClick = { workspace.decide(action.id, false) }) { Text("제외") }
                            TextButton(onClick = { editing = false to action.id; editText = action.text }) { Text("수정") }
                        }
                    }
                }
            }
            item {
                if (locked) {
                    Text("${state.publishedCount}개 추가됨 · 등록한 검토는 수정할 수 없습니다.", color = ReviewMint, modifier = Modifier.testTag("source_published"))
                    Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Quest에서 확인") }
                    TextButton(onClick = workspace::startNew) { Text("새 원문 시작") }
                } else {
                    val actions = session.review!!.actionCandidates
                    Button(onClick = workspace::requestConfirmation,
                        enabled = actions.any { it.status == CandidateStatus.ACCEPTED } && actions.none { it.status == CandidateStatus.SUGGESTED },
                        modifier = Modifier.fillMaxWidth().testTag("source_confirm")) { Text("선택한 할 일 최종 확인") }
                    Text("Google Tasks·Calendar 신규 등록과 번역은 후속 기능입니다.", color = ReviewMuted, fontSize = 12.sp)
                }
            }
        }
        item { TextButton(onClick = { leave() }) { Text("Quest로 돌아가기") }; Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun ReviewCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF183129), RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun reviewFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
    focusedLabelColor = ReviewMint, unfocusedLabelColor = ReviewMuted,
    focusedBorderColor = ReviewMint, unfocusedBorderColor = ReviewMuted,
    focusedSupportingTextColor = ReviewMuted, unfocusedSupportingTextColor = ReviewMuted,
)
