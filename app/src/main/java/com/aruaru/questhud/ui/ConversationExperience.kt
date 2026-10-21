package com.aruaru.questhud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aruaru.questhud.conversation.CandidateStatus
import com.aruaru.questhud.conversation.CandidateTarget
import com.aruaru.questhud.conversation.ConversationErrorSeverity
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.ConversationSession
import com.aruaru.questhud.conversation.ConversationSpeechController
import com.aruaru.questhud.conversation.ConversationSpeechEnvironment
import com.aruaru.questhud.conversation.ConversationSpeechPhase
import com.aruaru.questhud.conversation.ConversationStopReason
import com.aruaru.questhud.conversation.ConversationStatus
import com.aruaru.questhud.conversation.FinalTranslationProvenance
import com.aruaru.questhud.conversation.ProcessingLocation
import com.aruaru.questhud.conversation.Speaker
import com.aruaru.questhud.conversation.appendNextScriptedUtterance
import com.aruaru.questhud.conversation.hasMoreScriptedUtterances
import com.aruaru.questhud.conversation.newScriptedConversation
import com.aruaru.questhud.conversation.scriptedPostProcessing
import com.aruaru.questhud.conversation.scriptedOnlySpeechEnvironment
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

private val ConversationInk = Color(0xFF071310)
private val ConversationPanel = Color(0xF0142B24)
private val ConversationMint = Color(0xFF70F7C2)
private val ConversationGold = Color(0xFFFFD166)
private val ConversationMuted = Color(0xFF9BB8AE)
private val ListeningOrange = Color(0xFFFF8A4C)

private enum class ConversationInputMode {
    SCRIPTED,
    LIVE_MICROPHONE,
}

@Composable
fun ConversationExperience(
    lifecycleCoordinator: ConversationModeCoordinator,
    speechEnvironment: ConversationSpeechEnvironment = scriptedOnlySpeechEnvironment(),
    liveSpeechEnabled: Boolean = false,
    sourceReviewError: String? = null,
    onSourceReview: ((ConversationSession) -> Unit)? = null,
    onClose: () -> Unit,
) {
    var session by remember { mutableStateOf(newScriptedConversation()) }
    var participantLabel by remember { mutableStateOf(session.participant.label) }
    var inputMode by rememberSaveable { mutableStateOf(ConversationInputMode.SCRIPTED) }
    var remoteProcessingAccepted by rememberSaveable { mutableStateOf(false) }
    var permissionRequestInFlight by remember { mutableStateOf(false) }
    var permissionRequestAttempted by rememberSaveable { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var microphonePermissionGranted by remember(speechEnvironment) {
        mutableStateOf(speechEnvironment.isMicrophonePermissionGranted())
    }
    var initialLiveSpeaker by rememberSaveable { mutableStateOf(Speaker.PARTICIPANT) }
    var liveController by remember { mutableStateOf<ConversationSpeechController?>(null) }
    var showEndConfirmation by remember { mutableStateOf(false) }
    var showProcessingExitConfirmation by remember { mutableStateOf(false) }
    var showActionConfirmation by remember { mutableStateOf(false) }

    liveController?.let { controller ->
        LiveConversationExperience(
            lifecycleCoordinator = lifecycleCoordinator,
            controller = controller,
            onSourceReview = onSourceReview,
            sourceReviewError = sourceReviewError,
            onClose = {
                controller.close()
                onClose()
            },
        )
        return
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // Settings can change permission without an Activity-result callback or another UI event.
        microphonePermissionGranted = speechEnvironment.isMicrophonePermissionGranted()
        if (microphonePermissionGranted) permissionMessage = null
    }

    fun startLiveCapture() {
        runCatching {
            val controller = ConversationSpeechController(
                recognizer = speechEnvironment.createRecognizer(),
                participantLabel = participantLabel.ifBlank { "행인1" },
            )
            controller.begin(initialLiveSpeaker)
            liveController = controller
            permissionMessage = null
        }.onFailure { error ->
            permissionMessage = error.message ?: "음성 인식을 시작할 수 없습니다."
        }
    }

    DisposableEffect(lifecycleCoordinator) {
        val registration = lifecycleCoordinator.bindCapture {
            if (session.status == ConversationStatus.LISTENING) {
                session = session.pause()
            }
        }
        onDispose(registration::close)
    }

    LaunchedEffect(session.status) {
        if (session.status == ConversationStatus.PROCESSING) {
            delay(900L)
            session = runCatching {
                session.completeProcessing(scriptedPostProcessing(session))
            }.getOrElse { error ->
                session.fail(
                    message = error.message ?: "대화 처리 결과를 만들 수 없습니다.",
                    severity = ConversationErrorSeverity.RECOVERABLE,
                )
            }
        }
    }

    BackHandler {
        when (session.status) {
            ConversationStatus.LISTENING,
            ConversationStatus.PAUSED,
            -> showEndConfirmation = true
            ConversationStatus.PROCESSING -> showProcessingExitConfirmation = true
            else -> onClose()
        }
    }

    if (showEndConfirmation) {
        val hasCapturedUtterances = session.utterances.isNotEmpty()
        AlertDialog(
            onDismissRequest = { showEndConfirmation = false },
            title = { Text("대화를 종료할까요?") },
            text = {
                Text(
                    if (hasCapturedUtterances) {
                        "종료하면 입력을 먼저 끈 뒤 현재 발화만 검토합니다."
                    } else {
                        "검토할 발화가 없습니다. 입력을 끄고 검토 없이 Quest로 돌아갑니다."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConfirmation = false
                        if (hasCapturedUtterances) {
                            session = session.stop(System.currentTimeMillis())
                        } else {
                            onClose()
                        }
                    },
                ) {
                    Text(if (hasCapturedUtterances) "입력 종료 후 검토" else "검토 없이 종료")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEndConfirmation = false }) { Text("계속 대화") }
            },
        )
    }

    if (showProcessingExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showProcessingExitConfirmation = false },
            title = { Text("처리를 중단할까요?") },
            text = { Text("입력은 이미 꺼져 있습니다. 현재 대화 검토 결과는 저장되지 않습니다.") },
            confirmButton = {
                Button(onClick = onClose) { Text("중단하고 Quest로") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showProcessingExitConfirmation = false }) { Text("처리 계속") }
            },
        )
    }

    val acceptedActions = session.review?.actionCandidates.orEmpty()
        .filter { it.status == CandidateStatus.ACCEPTED }
    if (showActionConfirmation) {
        AlertDialog(
            onDismissRequest = { showActionConfirmation = false },
            title = { Text("승인 항목을 확정할까요?") },
            text = {
                Text(
                    acceptedActions.joinToString(separator = "\n") { candidate ->
                        "• ${candidate.text} → ${candidate.target.displayName()}"
                    }.ifBlank { "승인할 항목이 없습니다." },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        session = session.confirmApprovedActions()
                        showActionConfirmation = false
                    },
                ) { Text("확정") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showActionConfirmation = false }) { Text("다시 검토") }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF1B4035), ConversationInk)))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        CollapsedQuestHandle("TODAY", Modifier.align(Alignment.CenterStart))
        CollapsedQuestHandle("NEXT", Modifier.align(Alignment.CenterEnd))

        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            val contentWidth = if (maxWidth < 600.dp) 1f else 0.78f
            val compactHandleInset = if (maxWidth < 600.dp) 48.dp else 0.dp
            LazyColumn(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(contentWidth)
                    .padding(horizontal = compactHandleInset)
                    .testTag("conversation_content"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { ConversationHeader(session, inputMode) }
                if (session.status == ConversationStatus.REVIEW) {
                    conversationReviewItems(
                        session = session,
                        onDecision = { id, decision, target ->
                            session = session.reviewAction(id, decision, target)
                        },
                        onResetDecision = { id -> session = session.resetActionReview(id) },
                        onEditTranslation = { id, text -> session = session.editFinalTranslation(id, text) },
                        onEditSummary = { index, text -> session = session.editSummary(index, text) },
                        onEditDecision = { index, text -> session = session.editDecision(index, text) },
                        onEditAction = { id, text -> session = session.editActionCandidateText(id, text) },
                        onRequestConfirmation = { showActionConfirmation = true },
                        onDone = onClose,
                    )
                } else {
                    item {
                        when (session.status) {
                ConversationStatus.READY -> ConversationSetup(
                    participantLabel = participantLabel,
                    onParticipantLabelChange = { participantLabel = it.take(40) },
                    inputMode = inputMode,
                    onInputModeChange = {
                        inputMode = it
                        permissionMessage = null
                    },
                    liveSpeechEnabled = liveSpeechEnabled,
                    speechEnvironment = speechEnvironment,
                    remoteProcessingAccepted = remoteProcessingAccepted,
                    onRemoteProcessingAcceptedChange = { remoteProcessingAccepted = it },
                    permissionRequestInFlight = permissionRequestInFlight,
                    permissionRequestAttempted = permissionRequestAttempted,
                    permissionMessage = permissionMessage,
                    microphonePermissionGranted = microphonePermissionGranted,
                    initialLiveSpeaker = initialLiveSpeaker,
                    onInitialLiveSpeakerChange = { initialLiveSpeaker = it },
                    onOpenSettings = speechEnvironment.openAppSettings,
                    onStart = {
                        if (inputMode == ConversationInputMode.SCRIPTED) {
                            session = session.renameParticipant(participantLabel.ifBlank { "행인1" })
                                .start(System.currentTimeMillis())
                        } else if (speechEnvironment.isMicrophonePermissionGranted()) {
                            startLiveCapture()
                        } else {
                            permissionRequestInFlight = true
                            permissionRequestAttempted = true
                            permissionMessage = null
                            speechEnvironment.requestMicrophonePermission { granted ->
                                permissionRequestInFlight = false
                                microphonePermissionGranted = granted
                                if (granted) {
                                    startLiveCapture()
                                } else {
                                    permissionMessage = "마이크 권한이 없어 입력을 시작하지 않았습니다."
                                }
                            }
                        }
                    },
                )
                ConversationStatus.LISTENING,
                ConversationStatus.PAUSED,
                -> ConversationLive(
                    session = session,
                    onAddUtterance = {
                        session = session.appendNextScriptedUtterance(System.currentTimeMillis())
                    },
                    onPauseResume = {
                        session = if (session.status == ConversationStatus.LISTENING) {
                            session.pause()
                        } else {
                            session.resume()
                        }
                    },
                    onEnd = { session = session.stop(System.currentTimeMillis()) },
                )
                ConversationStatus.PROCESSING -> ProcessingPanel()
                ConversationStatus.REVIEW -> Unit
                ConversationStatus.ERROR -> ErrorPanel(
                    message = session.error?.message.orEmpty(),
                    canRetry = session.error?.severity == ConversationErrorSeverity.RECOVERABLE,
                    onRetry = { session = session.retryAfterError() },
                    onClose = onClose,
                )
                ConversationStatus.CLOSED -> Unit
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun ConversationHeader(session: ConversationSession, inputMode: ConversationInputMode) {
    val listening = session.status == ConversationStatus.LISTENING
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(9.dp)
                    .height(9.dp)
                    .background(if (listening) ListeningOrange else ConversationMuted, CircleShape),
            )
            Text(
                when (session.status) {
                    ConversationStatus.READY -> "CONVERSATION READY"
                    ConversationStatus.LISTENING -> "SCRIPTED LISTENING"
                    ConversationStatus.PAUSED -> "PAUSED · INPUT OFF"
                    ConversationStatus.PROCESSING -> "PROCESSING · INPUT OFF"
                    ConversationStatus.REVIEW -> "REVIEW · INPUT OFF"
                    ConversationStatus.ERROR -> "ERROR · INPUT OFF"
                    ConversationStatus.CLOSED -> "CLOSED"
                },
                color = if (listening) ListeningOrange else ConversationMint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
            )
        }
        Text(
            "CONVERSATION MODE",
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            if (inputMode == ConversationInputMode.SCRIPTED) "JA → KO · SCRIPTED PROVIDER · NO MICROPHONE"
            else "JA ORIGINAL · MICROPHONE PREVIEW · TRANSLATION NOT PROVIDED",
            color = ConversationMuted,
            fontSize = 12.sp,
            letterSpacing = 1.1.sp,
        )
    }
}

@Composable
private fun ErrorPanel(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    ConversationCard {
        Text(
            "대화 처리를 완료하지 못했습니다",
            color = ListeningOrange,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            message.ifBlank { "현재 대화 데이터를 처리할 수 없습니다." },
            color = Color.White,
            fontSize = 14.sp,
            lineHeight = 21.sp,
        )
        Text("입력은 꺼져 있습니다.", color = ConversationMint, fontSize = 12.sp)
        if (canRetry) {
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("다시 시도") }
        }
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Quest로 돌아가기") }
    }
}

@Composable
private fun ConversationSetup(
    participantLabel: String,
    onParticipantLabelChange: (String) -> Unit,
    inputMode: ConversationInputMode,
    onInputModeChange: (ConversationInputMode) -> Unit,
    liveSpeechEnabled: Boolean,
    speechEnvironment: ConversationSpeechEnvironment,
    remoteProcessingAccepted: Boolean,
    onRemoteProcessingAcceptedChange: (Boolean) -> Unit,
    permissionRequestInFlight: Boolean,
    permissionRequestAttempted: Boolean,
    permissionMessage: String?,
    microphonePermissionGranted: Boolean,
    initialLiveSpeaker: Speaker,
    onInitialLiveSpeakerChange: (Speaker) -> Unit,
    onOpenSettings: () -> Unit,
    onStart: () -> Unit,
) {
    val capability = speechEnvironment.capability
    val permissionPermanentlyDenied = permissionRequestAttempted &&
        !microphonePermissionGranted &&
        !speechEnvironment.shouldShowMicrophoneRationale()
    val mayUseRemoteProcessing = capability.processingLocation != ProcessingLocation.ON_DEVICE
    val liveAvailable = liveSpeechEnabled && capability.available
    val liveStartEnabled = liveAvailable &&
        (!mayUseRemoteProcessing || remoteProcessingAccepted) &&
        !permissionRequestInFlight &&
        !permissionPermanentlyDenied

    ConversationCard {
        Text("SETUP", color = ConversationGold, fontSize = 12.sp, letterSpacing = 1.5.sp)
        Text(
            "입력 방식을 선택하세요. 한 세션 안에서 스크립트와 실제 음성을 섞지 않습니다.",
            color = Color.White,
            fontSize = 14.sp,
            lineHeight = 21.sp,
        )
        ProviderChoice(
            title = "스크립트 데모",
            detail = "권한 없이 고정된 일본어 발화·번역·검토 흐름을 재현합니다.",
            selected = inputMode == ConversationInputMode.SCRIPTED,
            enabled = true,
            testTag = "provider_scripted",
            onClick = { onInputModeChange(ConversationInputMode.SCRIPTED) },
        )
        ProviderChoice(
            title = "기기 마이크 · 발화 단위",
            detail = when {
                !liveSpeechEnabled -> "XR 실기기 검증 전에는 일반 Android 2D 화면에서만 사용할 수 있습니다."
                !capability.available -> capability.disclosure
                else -> "한 번에 한 발화만 듣습니다. 자동 상시 녹음이나 화자 추론은 하지 않습니다."
            },
            selected = inputMode == ConversationInputMode.LIVE_MICROPHONE,
            enabled = liveAvailable,
            testTag = "provider_live",
            onClick = { onInputModeChange(ConversationInputMode.LIVE_MICROPHONE) },
        )
        OutlinedTextField(
            value = participantLabel,
            onValueChange = onParticipantLabelChange,
            label = { Text("상대 표시 이름") },
            supportingText = { Text("직접 입력만 사용 · 자동 신원 연결 없음") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (inputMode == ConversationInputMode.LIVE_MICROPHONE) {
            Text("첫 발화 화자", color = ConversationMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeakerChoice(
                    label = participantLabel.ifBlank { "행인1" },
                    selected = initialLiveSpeaker == Speaker.PARTICIPANT,
                    modifier = Modifier.weight(1f),
                    testTag = "speaker_participant",
                    onClick = { onInitialLiveSpeakerChange(Speaker.PARTICIPANT) },
                )
                SpeakerChoice(
                    label = "나",
                    selected = initialLiveSpeaker == Speaker.SELF,
                    modifier = Modifier.weight(1f),
                    testTag = "speaker_self",
                    onClick = { onInitialLiveSpeakerChange(Speaker.SELF) },
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0D1F1A), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (capability.processingLocation == ProcessingLocation.ON_DEVICE) {
                        "기기 내 음성 인식"
                    } else {
                        "시스템 음성 인식 · 원격 처리 가능"
                    },
                    color = if (capability.processingLocation == ProcessingLocation.ON_DEVICE) {
                        ConversationMint
                    } else {
                        ConversationGold
                    },
                    fontWeight = FontWeight.Bold,
                )
                Text(capability.disclosure, color = ConversationMuted, fontSize = 12.sp, lineHeight = 18.sp)
                Text(
                    "현재 단계는 일본어 원문 인식만 제공합니다. 번역·요약·액션 후보를 생성하지 않습니다.",
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                if (mayUseRemoteProcessing && capability.available) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = remoteProcessingAccepted,
                            onCheckedChange = onRemoteProcessingAcceptedChange,
                            modifier = Modifier.testTag("remote_processing_consent"),
                        )
                        Text(
                            "오디오가 시스템 인식 서비스에서 원격 처리될 수 있음을 확인했습니다.",
                            color = Color.White,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
            permissionMessage?.let { message ->
                Text(
                    message,
                    color = ListeningOrange,
                    fontSize = 13.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
            if (permissionPermanentlyDenied) {
                Text(
                    "Android 설정에서 마이크 권한을 허용한 뒤 다시 시작하세요. 설정 복귀만으로 녹음되지는 않습니다.",
                    color = ConversationMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth().testTag("open_microphone_settings"),
                ) { Text("앱 권한 설정 열기") }
            }
        }
        Button(
            onClick = onStart,
            enabled = if (inputMode == ConversationInputMode.SCRIPTED) {
                !permissionRequestInFlight
            } else {
                liveStartEnabled
            },
            colors = ButtonDefaults.buttonColors(containerColor = ConversationMint, contentColor = ConversationInk),
            modifier = Modifier.fillMaxWidth().testTag("start_conversation"),
        ) {
            Text(
                when {
                    permissionRequestInFlight -> "마이크 권한 확인 중"
                    inputMode == ConversationInputMode.LIVE_MICROPHONE -> "첫 발화 듣기"
                    else -> "스크립트 검증 시작"
                },
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ProviderChoice(
    title: String,
    detail: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().testTag(testTag),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) ConversationMint.copy(alpha = 0.12f) else Color.Transparent,
            contentColor = if (selected) ConversationMint else Color.White,
            disabledContentColor = ConversationMuted,
        ),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                if (selected) "● $title" else "○ $title",
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Start,
            )
            Text(detail, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Start)
        }
    }
}

@Composable
private fun SpeakerChoice(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    testTag: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.testTag(testTag),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) ConversationGold.copy(alpha = 0.14f) else Color.Transparent,
            contentColor = if (selected) ConversationGold else ConversationMuted,
        ),
    ) {
        Text(if (selected) "● $label" else "○ $label", maxLines = 1)
    }
}

@Composable
private fun ConversationLive(
    session: ConversationSession,
    onAddUtterance: () -> Unit,
    onPauseResume: () -> Unit,
    onEnd: () -> Unit,
) {
    ConversationCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(session.participant.label, color = ConversationGold, fontWeight = FontWeight.Bold)
            Text("발화 ${session.utterances.size}개", color = ConversationMuted, fontSize = 12.sp)
        }
        if (session.utterances.isEmpty()) {
            Text("첫 발화를 추가하면 원문과 빠른 번역을 확인할 수 있습니다.", color = ConversationMuted)
        } else {
            session.utterances.takeLast(3).forEach { utterance ->
                UtteranceCard(
                    speaker = when (utterance.speaker) {
                        Speaker.SELF -> "나"
                        Speaker.PARTICIPANT -> session.participant.label
                        Speaker.UNKNOWN -> "화자 미확정"
                    },
                    source = utterance.transcript,
                    translation = utterance.liveTranslation.orEmpty(),
                    provisional = true,
                )
            }
        }
        if (session.status == ConversationStatus.PAUSED) {
            Text(
                "입력이 일시정지되었습니다. 새 발화를 받지 않습니다.",
                color = ConversationGold,
                fontSize = 13.sp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onPauseResume,
                modifier = Modifier.weight(1f).testTag("pause_resume"),
            ) {
                Text(if (session.status == ConversationStatus.LISTENING) "일시정지" else "다시 듣기")
            }
            Button(
                onClick = onAddUtterance,
                enabled = session.status == ConversationStatus.LISTENING && session.hasMoreScriptedUtterances(),
                colors = ButtonDefaults.buttonColors(containerColor = ConversationMint, contentColor = ConversationInk),
                modifier = Modifier.weight(1.5f).testTag("next_utterance"),
            ) {
                Text(if (session.hasMoreScriptedUtterances()) "다음 발화" else "스크립트 완료")
            }
        }
        OutlinedButton(
            onClick = onEnd,
            enabled = session.utterances.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("end_and_review"),
        ) {
            Text("입력 종료 후 검토", color = ListeningOrange, fontWeight = FontWeight.Bold)
        }
        if (session.utterances.isEmpty()) {
            Text("검토하려면 발화를 하나 이상 추가하세요.", color = ConversationMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun LiveConversationExperience(
    lifecycleCoordinator: ConversationModeCoordinator,
    controller: ConversationSpeechController,
    onSourceReview: ((ConversationSession) -> Unit)?,
    sourceReviewError: String?,
    onClose: () -> Unit,
) {
    val captureState by controller.captureState.collectAsState()
    val session = captureState.session
    var nextSpeaker by rememberSaveable { mutableStateOf(Speaker.PARTICIPANT) }
    var showFinishConfirmation by remember { mutableStateOf(false) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleCoordinator, controller) {
        val registration = lifecycleCoordinator.bindCapture { reason ->
            when (reason) {
                ConversationStopReason.HOST_STOPPED -> controller.stopForHost()
                ConversationStopReason.MODE_EXITED -> controller.close()
            }
        }
        onDispose {
            registration.close()
            controller.close()
        }
    }

    LaunchedEffect(captureState.phase) {
        if (captureState.phase == ConversationSpeechPhase.FINISHING_SEGMENT) {
            delay(5_000L)
            controller.forceFinishAfterTimeout()
        }
    }

    BackHandler {
        if (captureState.phase == ConversationSpeechPhase.COMPLETE) {
            onClose()
        } else {
            showDiscardConfirmation = true
        }
    }

    if (showFinishConfirmation) {
        AlertDialog(
            onDismissRequest = { showFinishConfirmation = false },
            title = { Text("음성 입력을 종료할까요?") },
            text = {
                Text(
                    "마이크를 끄고 확정된 원문 ${session.utterances.size}개를 확인합니다. " +
                        "이번 단계에서는 번역·요약·액션 후보를 만들지 않습니다.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishConfirmation = false
                        controller.finish()
                    },
                ) { Text("입력 종료") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showFinishConfirmation = false }) { Text("계속") }
            },
        )
    }

    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmation = false },
            title = { Text("대화를 닫을까요?") },
            text = {
                Text(
                    "마이크를 즉시 끄고 현재 원문을 저장하지 않은 채 Quest로 돌아갑니다.",
                )
            },
            confirmButton = {
                Button(onClick = onClose) { Text("닫고 Quest로") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDiscardConfirmation = false }) { Text("계속") }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF1B4035), ConversationInk)))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        CollapsedQuestHandle("TODAY", Modifier.align(Alignment.CenterStart))
        CollapsedQuestHandle("NEXT", Modifier.align(Alignment.CenterEnd))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val contentWidth = if (maxWidth < 600.dp) 1f else 0.78f
            val compactHandleInset = if (maxWidth < 600.dp) 48.dp else 0.dp
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(contentWidth)
                    .padding(horizontal = compactHandleInset),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LiveConversationHeader(captureState)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("live_conversation_content"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    sourceReviewError?.let { message ->
                        item(key = "source-review-error") { Text(message, color = ListeningOrange) }
                    }
                    item(key = "live-disclosure") {
                        ConversationCard {
                            Text(
                                if (captureState.capability.processingLocation == ProcessingLocation.ON_DEVICE) {
                                    "기기 내 인식 · 일본어 원문"
                                } else {
                                    "시스템 인식 · 원격 처리 가능"
                                },
                                color = ConversationGold,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                captureState.capability.disclosure,
                                color = ConversationMuted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            Text(
                                "Quest HUD는 음성 데이터를 저장하지 않고 확정 원문만 메모리에 둡니다. 자동 화자 인식은 사용하지 않습니다.",
                                color = Color.White,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                    item(key = "live-transcript-heading") {
                        ConversationCard {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "확정 원문",
                                    color = ConversationGold,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text("${session.utterances.size}개", color = ConversationMuted, fontSize = 12.sp)
                            }
                            if (session.utterances.isEmpty() && session.draftTranscript.isBlank()) {
                                Text("아직 확정된 발화가 없습니다.", color = ConversationMuted)
                            }
                        }
                    }
                    items(items = session.utterances, key = { it.id }) { utterance ->
                        ConversationCard {
                            RawUtteranceCard(
                                speaker = utterance.speaker.displayName(session.participant.label),
                                source = utterance.transcript,
                                final = true,
                            )
                        }
                    }
                    if (session.draftTranscript.isNotBlank()) {
                        item(key = "live-draft") {
                            ConversationCard {
                                RawUtteranceCard(
                                    speaker = captureState.selectedSpeaker
                                        ?.displayName(session.participant.label)
                                        ?: "화자 미확정",
                                    source = session.draftTranscript,
                                    final = false,
                                )
                            }
                        }
                    }
                    item(key = "live-controls") {
                        LiveConversationControls(
                            captureState = captureState,
                            participantLabel = session.participant.label,
                            nextSpeaker = nextSpeaker,
                            onNextSpeakerChange = { nextSpeaker = it },
                            onBeginNext = { controller.beginNextUtterance(nextSpeaker) },
                            onPause = controller::pause,
                            onResume = controller::resume,
                            onRetry = controller::retry,
                            onFinish = { showFinishConfirmation = true },
                            onClose = onClose,
                            onSourceReview = onSourceReview,
                        )
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun LiveConversationHeader(captureState: com.aruaru.questhud.conversation.ConversationSpeechState) {
    val microphoneActive = captureState.microphoneActive
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(10.dp)
                    .height(10.dp)
                    .background(if (microphoneActive) ListeningOrange else ConversationMuted, CircleShape),
            )
            Text(
                liveCaptureStatus(captureState.phase),
                color = if (microphoneActive) ListeningOrange else ConversationMint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                modifier = Modifier
                    .testTag("microphone_status")
                    .semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        Text(
            "CONVERSATION MODE",
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "JA ORIGINAL · BOUNDED UTTERANCES",
            color = ConversationMuted,
            fontSize = 12.sp,
            letterSpacing = 1.1.sp,
        )
    }
}

@Composable
private fun LiveConversationControls(
    captureState: com.aruaru.questhud.conversation.ConversationSpeechState,
    participantLabel: String,
    nextSpeaker: Speaker,
    onNextSpeakerChange: (Speaker) -> Unit,
    onBeginNext: () -> Unit,
    onPause: () -> Boolean,
    onResume: () -> Boolean,
    onRetry: () -> Boolean,
    onFinish: () -> Unit,
    onClose: () -> Unit,
    onSourceReview: ((ConversationSession) -> Unit)?,
) {
    val session = captureState.session
    ConversationCard {
        when (captureState.phase) {
            ConversationSpeechPhase.STARTING,
            ConversationSpeechPhase.LISTENING,
            ConversationSpeechPhase.SPEAKING,
            ConversationSpeechPhase.PROCESSING_UTTERANCE,
            -> {
                Text(
                    if (captureState.microphoneActive) {
                        "현재 발화를 듣고 있습니다."
                    } else {
                        "마이크를 끄고 인식 결과를 정리하고 있습니다."
                    },
                    color = if (captureState.microphoneActive) ListeningOrange else ConversationMint,
                    fontWeight = FontWeight.Bold,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { onPause() },
                        modifier = Modifier.weight(1f).testTag("live_pause"),
                    ) { Text("일시정지") }
                    Button(
                        onClick = onFinish,
                        modifier = Modifier.weight(1f).testTag("live_finish"),
                    ) { Text("입력 종료") }
                }
            }

            ConversationSpeechPhase.BETWEEN_UTTERANCES -> {
                Text("마이크가 꺼져 있습니다. 다음 발화의 화자를 직접 선택하세요.", color = ConversationMint)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpeakerChoice(
                        label = participantLabel,
                        selected = nextSpeaker == Speaker.PARTICIPANT,
                        modifier = Modifier.weight(1f),
                        testTag = "next_speaker_participant",
                        onClick = { onNextSpeakerChange(Speaker.PARTICIPANT) },
                    )
                    SpeakerChoice(
                        label = "나",
                        selected = nextSpeaker == Speaker.SELF,
                        modifier = Modifier.weight(1f),
                        testTag = "next_speaker_self",
                        onClick = { onNextSpeakerChange(Speaker.SELF) },
                    )
                }
                Button(
                    onClick = onBeginNext,
                    modifier = Modifier.fillMaxWidth().testTag("listen_next_utterance"),
                ) { Text("다음 발화 듣기") }
                OutlinedButton(
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth().testTag("live_finish"),
                ) { Text("입력 종료") }
            }

            ConversationSpeechPhase.PAUSED -> {
                Text("입력이 일시정지되었습니다. 마이크는 꺼져 있습니다.", color = ConversationGold)
                Button(
                    onClick = { onResume() },
                    modifier = Modifier.fillMaxWidth().testTag("live_resume"),
                ) { Text("발화 대기로 돌아가기") }
                OutlinedButton(
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth().testTag("live_finish"),
                ) { Text("입력 종료") }
            }

            ConversationSpeechPhase.FINISHING_SEGMENT -> {
                Text("마이크를 끄고 마지막 인식 결과를 기다리고 있습니다.", color = ConversationGold)
                Text("결과가 오지 않으면 5초 후 안전하게 종료합니다.", color = ConversationMuted, fontSize = 12.sp)
            }

            ConversationSpeechPhase.COMPLETE -> {
                Text("음성 입력이 종료되었습니다.", color = ConversationMint, fontWeight = FontWeight.Bold)
                Text(
                    "확정 원문 ${session.utterances.size}개를 확인했습니다. 번역·요약·액션 추출은 아직 실행하지 않았습니다.",
                    color = Color.White,
                    lineHeight = 20.sp,
                )
                if (onSourceReview != null && session.utterances.isNotEmpty()) {
                    Button(onClick = { onSourceReview(session) }, modifier = Modifier.fillMaxWidth().testTag("live_source_review")) {
                        Text("원문 검토 후 할 일 만들기")
                    }
                }
                Button(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().testTag("live_done"),
                ) { Text("Quest로 돌아가기") }
            }

            ConversationSpeechPhase.ERROR -> {
                Text("음성 입력을 계속할 수 없습니다.", color = ListeningOrange, fontWeight = FontWeight.Bold)
                Text(session.error?.message.orEmpty(), color = Color.White, lineHeight = 20.sp)
                if (session.utterances.isNotEmpty()) {
                    Text("확정된 원문 ${session.utterances.size}개는 위에 유지됩니다.", color = ConversationMint)
                }
                if (session.error?.severity == ConversationErrorSeverity.RECOVERABLE) {
                    Button(
                        onClick = { onRetry() },
                        modifier = Modifier.fillMaxWidth().testTag("live_retry"),
                    ) { Text("발화 대기로 돌아가기") }
                }
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text("Quest로 돌아가기")
                }
            }

            ConversationSpeechPhase.OFF -> Text("음성 입력을 준비하고 있습니다.", color = ConversationMuted)
            ConversationSpeechPhase.CLOSED -> Text("음성 입력이 종료되었습니다.", color = ConversationMuted)
        }
    }
}

@Composable
private fun RawUtteranceCard(
    speaker: String,
    source: String,
    final: Boolean,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF0D1F1A), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(speaker, color = ConversationMint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(if (final) "원문 확정" else "인식 중 · 임시", color = ConversationMuted, fontSize = 12.sp)
        }
        Text(source, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
        Text("번역 어댑터 미연결", color = ConversationMuted, fontSize = 12.sp)
    }
}

private fun liveCaptureStatus(phase: ConversationSpeechPhase): String = when (phase) {
    ConversationSpeechPhase.STARTING -> "MIC ON · PREPARING"
    ConversationSpeechPhase.LISTENING -> "MIC ON · LISTENING"
    ConversationSpeechPhase.SPEAKING -> "MIC ON · SPEECH DETECTED"
    ConversationSpeechPhase.PROCESSING_UTTERANCE -> "MIC OFF · RECOGNIZING"
    ConversationSpeechPhase.BETWEEN_UTTERANCES -> "MIC OFF · READY"
    ConversationSpeechPhase.PAUSED -> "MIC OFF · PAUSED"
    ConversationSpeechPhase.FINISHING_SEGMENT -> "MIC OFF · FINISHING"
    ConversationSpeechPhase.COMPLETE -> "MIC OFF · COMPLETE"
    ConversationSpeechPhase.ERROR -> "MIC OFF · ERROR"
    ConversationSpeechPhase.OFF -> "MIC OFF"
    ConversationSpeechPhase.CLOSED -> "MIC OFF · CLOSED"
}

@Composable
private fun ProcessingPanel() {
    ConversationCard {
        Text("전체 문맥 반영 중", color = ConversationGold, fontWeight = FontWeight.Bold)
        Text(
            "번역을 보정하고 요약·결정사항·액션 후보를 만들고 있습니다.",
            color = Color.White,
            lineHeight = 21.sp,
        )
        Text("입력은 이미 꺼져 있습니다.", color = ConversationMint, fontSize = 13.sp)
    }
}

private fun LazyListScope.conversationReviewItems(
    session: ConversationSession,
    onDecision: (String, CandidateStatus, CandidateTarget?) -> Unit,
    onResetDecision: (String) -> Unit,
    onEditTranslation: (String, String) -> Unit,
    onEditSummary: (Int, String) -> Unit,
    onEditDecision: (Int, String) -> Unit,
    onEditAction: (String, String) -> Unit,
    onRequestConfirmation: () -> Unit,
    onDone: () -> Unit,
) {
    val review = requireNotNull(session.review)
    val accepted = review.actionCandidates.filter { it.status == CandidateStatus.ACCEPTED }
    val allCandidatesDecided = review.actionCandidates.isNotEmpty() &&
        review.actionCandidates.all { it.status != CandidateStatus.SUGGESTED }
    val utterancesById = session.utterances.associateBy { it.id }

    item(key = "translation-heading") {
        ConversationCard {
            Text(
                "문맥 반영 번역",
                color = ConversationGold,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            if (session.utterances.isEmpty()) {
                Text("인식된 발화가 없습니다.", color = ConversationMuted, fontSize = 13.sp)
            }
        }
    }
    items(items = session.utterances, key = { it.id }) { utterance ->
        ConversationCard {
            EditableUtteranceCard(
                speaker = when (utterance.speaker) {
                    Speaker.SELF -> "나"
                    Speaker.PARTICIPANT -> session.participant.label
                    Speaker.UNKNOWN -> "화자 미확정"
                },
                source = utterance.transcript,
                translation = requireNotNull(utterance.finalTranslation),
                provenance = requireNotNull(utterance.finalTranslationProvenance),
                onEdit = { onEditTranslation(utterance.id, it) },
            )
        }
    }
    item(key = "review-text") {
        ConversationCard {
            EditableReviewSection("요약", review.summary, onEditSummary)
            EditableReviewSection("결정사항", review.decisions, onEditDecision)
        }
    }
    item(key = "action-heading") {
        ConversationCard {
            Text(
                "액션 후보",
                color = ConversationGold,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            if (review.actionCandidates.isEmpty()) {
                Text("근거가 있는 액션 후보가 없습니다.", color = ConversationMuted, fontSize = 13.sp)
            }
        }
    }
    itemsIndexed(
        items = review.actionCandidates,
        key = { _, candidate -> "action-${candidate.id}" },
    ) { index, candidate ->
        ActionCandidateReviewCard(
            candidateId = candidate.id,
            candidateNumber = index + 1,
            text = candidate.text,
            assignee = candidate.assignee,
            participantLabel = session.participant.label,
            dueAt = candidate.dueAt,
            evidence = candidate.evidenceUtteranceIds.map { evidenceId ->
                val utterance = requireNotNull(utterancesById[evidenceId])
                ActionEvidence(
                    speaker = utterance.speaker.displayName(session.participant.label),
                    transcript = utterance.transcript,
                )
            },
            status = candidate.status,
            target = candidate.target,
            onDecision = onDecision,
            onResetDecision = onResetDecision,
            onEditAction = onEditAction,
        )
    }
    item(key = "review-footer") {
        ConversationCard {
            if (accepted.isNotEmpty()) {
                Button(
                    onClick = onRequestConfirmation,
                    enabled = allCandidatesDecided && !session.approvedActionsConfirmed,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ConversationGold,
                        contentColor = ConversationInk,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("confirm_actions"),
                ) {
                    Text(
                        if (session.approvedActionsConfirmed) "승인 항목 확정됨" else "승인 항목 최종 확인",
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (!allCandidatesDecided) {
                    Text(
                        "모든 액션 후보를 선택하거나 제외한 뒤 최종 확인할 수 있습니다.",
                        color = ConversationMuted,
                        fontSize = 12.sp,
                    )
                }
            }
            if (session.approvedActionsConfirmed) {
                Text(
                    "${session.approvedExports().size}개 항목이 검토 완료되었습니다. 이 프로토타입은 실제로 등록하지 않습니다.",
                    color = ConversationMint,
                    fontSize = 13.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ConversationMint,
                    contentColor = ConversationInk,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Quest로 돌아가기", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private data class ActionEvidence(
    val speaker: String,
    val transcript: String,
)

@Composable
private fun ActionCandidateReviewCard(
    candidateId: String,
    candidateNumber: Int,
    text: String,
    assignee: Speaker,
    participantLabel: String,
    dueAt: Long?,
    evidence: List<ActionEvidence>,
    status: CandidateStatus,
    target: CandidateTarget?,
    onDecision: (String, CandidateStatus, CandidateTarget?) -> Unit,
    onResetDecision: (String) -> Unit,
    onEditAction: (String, String) -> Unit,
) {
    val accessibleCandidateName = "액션 후보 $candidateNumber, $text"
    ConversationCard {
        Column(
            Modifier
                .fillMaxWidth()
                .border(1.dp, ConversationMuted.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(14.dp)
                .semantics { contentDescription = accessibleCandidateName },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EditableValueField(
                value = text,
                label = "액션 후보 $candidateNumber 내용",
                onCommit = { onEditAction(candidateId, it) },
            )
            Text(
                "담당 · ${assignee.displayName(participantLabel)}",
                color = Color.White,
                fontSize = 13.sp,
            )
            Text(
                "마감 · ${dueAt.displayDueAt()}",
                color = Color.White,
                fontSize = 13.sp,
            )
            Text(
                "근거 발화 원문",
                color = ConversationMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            evidence.forEach { evidenceLine ->
                Text(
                    "${evidenceLine.speaker}: ${evidenceLine.transcript}",
                    color = ConversationMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
            when (status) {
                CandidateStatus.SUGGESTED -> {
                    CandidateButton(
                        label = "Quest 후보로 선택",
                        accessibleCandidateName = accessibleCandidateName,
                        testTag = "action_${candidateId}_quest",
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        onDecision(candidateId, CandidateStatus.ACCEPTED, CandidateTarget.QUEST)
                    }
                    CandidateButton(
                        label = "Tasks 후보로 선택",
                        accessibleCandidateName = accessibleCandidateName,
                        testTag = "action_${candidateId}_tasks",
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        onDecision(candidateId, CandidateStatus.ACCEPTED, CandidateTarget.TASKS)
                    }
                    if (dueAt != null) {
                        CandidateButton(
                            label = "Calendar 후보로 선택",
                            accessibleCandidateName = accessibleCandidateName,
                            testTag = "action_${candidateId}_calendar",
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            onDecision(candidateId, CandidateStatus.ACCEPTED, CandidateTarget.CALENDAR)
                        }
                    } else {
                        Text(
                            "Calendar는 날짜·시간 미리보기가 준비된 후보에서만 선택할 수 있습니다.",
                            color = ConversationMuted,
                            fontSize = 12.sp,
                        )
                    }
                    OutlinedButton(
                        onClick = { onDecision(candidateId, CandidateStatus.DISMISSED, null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("action_${candidateId}_dismiss")
                            .semantics { contentDescription = "$accessibleCandidateName: 후보 제외" },
                    ) {
                        Text("후보 제외", color = ConversationMuted)
                    }
                }
                CandidateStatus.ACCEPTED -> {
                    Text(
                        "${target.displayName()} 후보로 선택됨 · 아직 등록되지 않음",
                        color = ConversationMint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    TextButton(
                        onClick = { onResetDecision(candidateId) },
                        modifier = Modifier
                            .testTag("action_${candidateId}_reset")
                            .semantics { contentDescription = "$accessibleCandidateName: 선택 취소" },
                    ) { Text("선택 취소") }
                }
                CandidateStatus.DISMISSED -> {
                    Text("후보에서 제외됨", color = ConversationMuted, fontSize = 12.sp)
                    TextButton(
                        onClick = { onResetDecision(candidateId) },
                        modifier = Modifier
                            .testTag("action_${candidateId}_reset")
                            .semantics { contentDescription = "$accessibleCandidateName: 제외 되돌리기" },
                    ) { Text("되돌리기") }
                }
            }
        }
    }
}

@Composable
private fun CandidateButton(
    label: String,
    accessibleCandidateName: String,
    testTag: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .testTag(testTag)
            .semantics { contentDescription = "$accessibleCandidateName: $label" },
    ) {
        Text(label, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun EditableReviewSection(title: String, lines: List<String>, onEdit: (Int, String) -> Unit) {
    Text(title, color = ConversationGold, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
    if (lines.isEmpty()) {
        Text("없음", color = ConversationMuted, fontSize = 13.sp)
    }
    lines.forEachIndexed { index, line ->
        EditableValueField(value = line, label = "$title ${index + 1}", onCommit = { onEdit(index, it) })
    }
}

@Composable
private fun EditableUtteranceCard(
    speaker: String,
    source: String,
    translation: String,
    provenance: FinalTranslationProvenance,
    onEdit: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF0D1F1A), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(speaker, color = ConversationMint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                if (provenance == FinalTranslationProvenance.USER_EDITED) "사용자 수정" else "전체 문맥 반영",
                color = ConversationMuted,
                fontSize = 12.sp,
            )
        }
        Text(source, color = Color.White, fontSize = 15.sp)
        EditableValueField(value = translation, label = "보정 번역", onCommit = onEdit)
    }
}

@Composable
private fun EditableValueField(
    value: String,
    label: String,
    onCommit: (String) -> Unit,
) {
    var draft by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = draft,
        onValueChange = { draft = it },
        label = { Text(label) },
        supportingText = if (draft != value && draft.isNotBlank()) {
            { Text("수정 내용을 적용하세요.") }
        } else {
            null
        },
        trailingIcon = if (draft != value && draft.isNotBlank()) {
            {
                TextButton(onClick = { onCommit(draft.trim()) }) { Text("적용") }
            }
        } else {
            null
        },
        isError = draft.isBlank(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun UtteranceCard(
    speaker: String,
    source: String,
    translation: String,
    provisional: Boolean,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF0D1F1A), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(speaker, color = ConversationMint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                if (provisional) "빠른 번역 · 임시" else "전체 문맥 반영",
                color = ConversationMuted,
                fontSize = 12.sp,
            )
        }
        Text(source, color = Color.White, fontSize = 15.sp)
        Text(translation, color = ConversationGold, fontSize = 14.sp)
    }
}

@Composable
private fun ConversationCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ConversationPanel, RoundedCornerShape(22.dp))
            .border(1.dp, ConversationMint.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun CollapsedQuestHandle(label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .width(42.dp)
            .background(ConversationPanel, RoundedCornerShape(14.dp))
            .padding(vertical = 18.dp, horizontal = 5.dp)
            .semantics { contentDescription = "$label Quest 패널 축소됨" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label.take(1), color = ConversationGold, fontWeight = FontWeight.Black)
        Text("QUESTS\nCOLLAPSED", color = ConversationMuted, fontSize = 10.sp, textAlign = TextAlign.Center)
    }
}

private fun CandidateTarget?.displayName(): String = when (this) {
    CandidateTarget.QUEST -> "Quest"
    CandidateTarget.CALENDAR -> "Calendar"
    CandidateTarget.TASKS -> "Tasks"
    null -> "미선택"
}

private fun Speaker.displayName(participantLabel: String): String = when (this) {
    Speaker.SELF -> "나"
    Speaker.PARTICIPANT -> participantLabel
    Speaker.UNKNOWN -> "담당 미확정"
}

private fun Long?.displayDueAt(): String = this?.let { timestamp ->
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))
} ?: "미지정"
