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
    var draftInput by remember(workspace) { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var showRecovery by remember { mutableStateOf(false) }
    var showCleanup by remember { mutableStateOf(false) }
    val localQuests by workspace.localQuests.collectAsState()
    var showDeleteAll by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    val session = state.session
    val locked = state.publishedCount != null
    val available = !state.busy && !state.storageBlocked
    LaunchedEffect(session?.id) { draftInput = null; if (session != null) showCapture = false }
    if (showRecovery) AlertDialog(onDismissRequest = { showRecovery = false },
        title = { Text("읽지 못한 저장 내용을 초기화할까요?") },
        text = { Text("원문과 로컬 Quest 파일을 빈 내용으로 교체합니다. 복구할 수 없습니다. 새 버전 파일일 수 있으므로 앱 업데이트와 다시 불러오기를 먼저 확인하세요.") },
        confirmButton = { TextButton(enabled = !state.busy, onClick = { workspace.resetUnreadableStorage(); draftInput = null; showRecovery = false }) { Text("저장 파일 초기화") } },
        dismissButton = { TextButton(onClick = { showRecovery = false }) { Text("취소") } })
    if (showCleanup) AlertDialog(onDismissRequest = { showCleanup = false },
        title = { Text("이전 검토의 완료 Quest를 삭제할까요?") },
        text = { Text("현재 원문과 연결된 등록 Quest는 유지합니다. 이전 검토의 완료 Quest만 삭제하며 되돌릴 수 없습니다.") },
        confirmButton = { TextButton(enabled = available, onClick = { workspace.removeCompletedLocal(); showCleanup = false }) { Text("완료 Quest 정리") } },
        dismissButton = { TextButton(onClick = { showCleanup = false }) { Text("취소") } })
    if (showNew) AlertDialog(onDismissRequest = { showNew = false },
        title = { Text("현재 원문을 삭제하고 새로 시작할까요?") },
        text = { Text("현재 원문과 검토만 기기에서 삭제합니다. 등록한 Quest는 유지됩니다.") },
        confirmButton = { TextButton(enabled = available, onClick = { workspace.startNew(); showNew = false }) { Text("원문 삭제 후 새 입력") } },
        dismissButton = { TextButton(onClick = { showNew = false }) { Text("취소") } })
    if (showDeleteAll) AlertDialog(onDismissRequest = { showDeleteAll = false },
        title = { Text("로컬 저장 내용을 모두 삭제할까요?") },
        text = { Text("현재 원문·검토와 직접 등록한 모든 로컬 Quest를 기기에서 삭제합니다. 되돌릴 수 없습니다. Google 데이터는 이 작업의 대상이 아닙니다.") },
        confirmButton = { TextButton(enabled = available, onClick = { workspace.deleteAllLocal(); draftInput = null; showDeleteAll = false }) { Text("모두 삭제") } },
        dismissButton = { TextButton(onClick = { showDeleteAll = false }) { Text("취소") } })

    if (showCapture) {
        ConversationExperience(coordinator, speechEnvironment, liveSpeechEnabled,
            sourceReviewError = state.error,
            onSourceReview = { if (available) workspace.reviewCapture(it) },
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
        text = { Text("원문과 검토는 기기에 저장되어 앱 종료 후에도 유지됩니다. 현재 원문을 삭제하면 되돌릴 수 없습니다. 등록한 Quest는 유지됩니다.") },
        confirmButton = { TextButton(onClick = { showDiscard = false; onClose() }) { Text("유지하고 Quest로") } },
        dismissButton = { TextButton(enabled = available, onClick = { workspace.startNew(); showDiscard = false; onClose() }) { Text("삭제하고 나가기") } },
    )
    editing?.let { selected ->
        AlertDialog(onDismissRequest = { editing = null }, title = { Text(if (selected.first) "원문 수정" else "할 일 수정") },
            text = { OutlinedTextField(editText, { if (it.length <= if (selected.first) 4000 else 200) editText = it },
                label = { Text("수정하면 승인 내용을 다시 확인합니다") }, modifier = Modifier.testTag("source_edit_field")) },
            confirmButton = { TextButton(enabled = available && editText.isNotBlank(), onClick = {
                if (selected.first) workspace.editSource(selected.second, editText) else workspace.editAction(selected.second, editText)
                editing = null
            }) { Text("수정 적용") } },
            dismissButton = { TextButton(enabled = available, onClick = { editing = null }) { Text("취소") } })
    }
    if (state.confirmationRevision != null && session != null) {
        val accepted = session.review!!.actionCandidates.filter { it.status == CandidateStatus.ACCEPTED }
        AlertDialog(onDismissRequest = workspace::cancelConfirmation,
            title = { Text("${accepted.size}개를 Quest에 추가할까요?") },
            text = { Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                Text(accepted.joinToString("\n") { "• ${it.text}" })
                Spacer(Modifier.height(12.dp))
                Text("대상: 이 앱의 로컬 Quest\nGoogle에 전송하지 않습니다. 기기에 저장되어 앱 종료 후에도 유지됩니다.", fontSize = 13.sp)
            } },
            confirmButton = { TextButton(enabled = available, onClick = workspace::publishConfirmed, modifier = Modifier.testTag("source_publish")) { Text("Quest에 추가") } },
            dismissButton = { TextButton(onClick = workspace::cancelConfirmation) { Text("다시 검토") } })
    }

    LazyColumn(Modifier.fillMaxSize().background(ReviewInk).padding(horizontal = 22.dp).testTag("source_content"),
        contentPadding = PaddingValues(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(key = "header") {
            Text("SOURCE → QUEST", color = ReviewMint, fontSize = 12.sp, letterSpacing = 2.sp)
            Text(if (locked) "검토한 할 일을 추가했습니다" else if (session == null) "내 원문에서 할 일 만들기" else "원문을 확인하고 할 일을 고르세요",
                color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("마이크 꺼짐 · 기기 내부 저장 · 앱 종료 후 유지", color = ReviewMuted, fontSize = 12.sp)
            if (state.busy) Text("기기 저장 내용을 처리 중…", color = ReviewMint, modifier = Modifier.testTag("local_storage_busy"))
            state.error?.let { Text(it, color = Color(0xFFFFBC9A), modifier = Modifier.testTag("source_error")) }
            if (state.storageBlocked) {
                Button(onClick = workspace::reload, enabled = !state.busy) { Text("기기 저장 다시 불러오기") }
                if (state.storageReadFailed) TextButton(enabled = !state.busy, onClick = { showRecovery = true }) { Text("읽지 못한 저장 파일 초기화") }
            }
        }
        if (session == null) {
            item(key = "input") {
                OutlinedTextField(value = draftInput ?: state.input, onValueChange = {
                        if (it.length <= 4000) draftInput = it
                        workspace.input(it)
                    }, enabled = !state.storageBlocked,
                    label = { Text("메모 또는 대화 원문") }, minLines = 4,
                    supportingText = { Text("${(draftInput ?: state.input).length}/4000 · 저장 완료 후 앱 종료·재실행에도 유지") },
                    colors = reviewFieldColors(), modifier = Modifier.fillMaxWidth().testTag("source_input"))
                if (!state.busy && (state.error != null || (draftInput != null && draftInput != state.input))) TextButton(enabled = available, onClick = { workspace.input(draftInput ?: state.input, force = true) }) { Text("입력 다시 저장") }
                Button(onClick = workspace::reviewText, enabled = available && state.error == null && (draftInput == null || draftInput == state.input) && state.input.isNotBlank(), modifier = Modifier.fillMaxWidth().testTag("source_review")) { Text("원문 검토") }
            }
            item(key = "capture") { OutlinedButton(enabled = available, onClick = { showCapture = true }, modifier = Modifier.fillMaxWidth()) { Text("음성 미리보기 / 예제 열기") } }
        } else {
            item(key = "source_heading") { Text("1  원문과 근거", color = ReviewMint, fontWeight = FontWeight.Bold) }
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
                        TextButton(enabled = available, onClick = { evidenceId = utterance.id }, modifier = Modifier.testTag("source_evidence_${utterance.sequence}")) {
                            Text(if (evidenceId == utterance.id) "✓ 선택한 근거" else "이 원문을 근거로 선택")
                        }
                        TextButton(enabled = available, onClick = { editing = true to utterance.id; editText = utterance.transcript }) { Text("원문 수정") }
                    }
                }
            }
            if (!locked) item(key = "candidate_input") {
                Text("2  할 일 직접 작성", color = ReviewMint, fontWeight = FontWeight.Bold)
                Text("원문 근거를 하나 선택하세요. 자동으로 내용을 추측하지 않습니다.", color = ReviewMuted, fontSize = 12.sp)
                OutlinedTextField(candidateText, { if (it.length <= 200) candidateText = it },
                    label = { Text("할 일 제목") }, colors = reviewFieldColors(), modifier = Modifier.fillMaxWidth().testTag("source_action_input"))
                Button(onClick = { workspace.addAction(candidateText, requireNotNull(evidenceId)); candidateText = "" },
                    enabled = available && evidenceId != null && candidateText.isNotBlank() && session.review!!.actionCandidates.size < 20,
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
                            TextButton(enabled = available, onClick = { workspace.decide(action.id, true) }, modifier = Modifier.testTag("source_accept_${action.id}")) { Text("선택") }
                            TextButton(enabled = available, onClick = { workspace.decide(action.id, false) }) { Text("제외") }
                            TextButton(enabled = available, onClick = { editing = false to action.id; editText = action.text }) { Text("수정") }
                        }
                    }
                }
            }
            item(key = "publish_actions") {
                if (locked) {
                    Text("${state.publishedCount}개 추가됨 · 등록한 검토는 수정할 수 없습니다.", color = ReviewMint, modifier = Modifier.testTag("source_published"))
                    Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Quest에서 확인") }
                    TextButton(enabled = available, onClick = { showNew = true }) { Text("원문 삭제 후 새 입력") }
                } else {
                    val actions = session.review!!.actionCandidates
                    Button(onClick = workspace::requestConfirmation,
                        enabled = available && actions.any { it.status == CandidateStatus.ACCEPTED } && actions.none { it.status == CandidateStatus.SUGGESTED },
                        modifier = Modifier.fillMaxWidth().testTag("source_confirm")) { Text("선택한 할 일 최종 확인") }
                    Text("Google Tasks·Calendar 신규 등록과 번역은 후속 기능입니다.", color = ReviewMuted, fontSize = 12.sp)
                }
            }
        }
        item(key = "retention") {
            Text("${localQuests.size}/1,000개 로컬 Quest 저장됨", color = ReviewMuted, fontSize = 12.sp)
            TextButton(enabled = available && localQuests.any { it.completed }, onClick = { showCleanup = true }) { Text("이전 검토의 완료 Quest 정리") }
            Text("현재 원문·검토 1건과 로컬 Quest를 기기에 보관합니다. 자동 백업 없음. 앱 삭제·데이터 초기화 시 삭제됩니다.", color = ReviewMuted, fontSize = 12.sp)
            TextButton(enabled = available, onClick = { showDeleteAll = true }) { Text("로컬 저장 내용 모두 삭제") }
        }
        item(key = "exit") { TextButton(onClick = { leave() }) { Text("Quest로 돌아가기") }; Spacer(Modifier.height(20.dp)) }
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
