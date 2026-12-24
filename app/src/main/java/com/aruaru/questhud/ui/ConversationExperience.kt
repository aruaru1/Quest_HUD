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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import com.aruaru.questhud.R
import com.aruaru.questhud.conversation.AndroidSpeechRecognizerFactory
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
import com.aruaru.questhud.conversation.SCRIPTED_ONLY_DISCLOSURE
import com.aruaru.questhud.conversation.SegmentedSpeechRecognizerPort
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
    val defaultParticipantLabel = stringResource(R.string.conversation_default_participant)
    val startFailedMessage = stringResource(R.string.conversation_start_failed)
    val processingFailedMessage = stringResource(R.string.conversation_processing_failed)
    var session by remember { mutableStateOf(newScriptedConversation()) }
    var participantLabel by remember { mutableStateOf(defaultParticipantLabel) }
    var selectedMode by rememberSaveable { mutableStateOf(ConversationInputMode.SCRIPTED) }
    val inputMode = if (liveSpeechEnabled) selectedMode else ConversationInputMode.SCRIPTED
    val canStartLive by rememberUpdatedState(liveSpeechEnabled && inputMode == ConversationInputMode.LIVE_MICROPHONE)
    var remoteProcessingAccepted by rememberSaveable { mutableStateOf(false) }
    var permissionRequestInFlight by remember(liveSpeechEnabled, inputMode) { mutableStateOf(false) }
    var permissionRequestAttempted by rememberSaveable { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf<UiText?>(null) }
    var microphonePermissionGranted by remember(speechEnvironment) {
        mutableStateOf(speechEnvironment.isMicrophonePermissionGranted())
    }
    var initialLiveSpeaker by rememberSaveable { mutableStateOf(Speaker.PARTICIPANT) }
    var liveController by remember(liveSpeechEnabled) { mutableStateOf<ConversationSpeechController?>(null) }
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
        if (!canStartLive) return
        runCatching {
            val controller = ConversationSpeechController(
                recognizer = speechEnvironment.createRecognizer(),
                participantLabel = participantLabel.ifBlank { defaultParticipantLabel },
            )
            controller.begin(initialLiveSpeaker)
            liveController = controller
            permissionMessage = null
        }.onFailure { error ->
            permissionMessage = UiText.Raw(error.message ?: startFailedMessage)
        }
    }

    DisposableEffect(lifecycleCoordinator, liveSpeechEnabled, inputMode) {
        val registration = lifecycleCoordinator.bindCapture { reason ->
            permissionRequestInFlight = false
            // A grant can start capture just before the host stops, ahead of the live screen's own binding.
            when (reason) {
                ConversationStopReason.HOST_STOPPED -> liveController?.stopForHost()
                ConversationStopReason.MODE_EXITED -> liveController?.close()
            }
            if (session.status == ConversationStatus.LISTENING) {
                session = session.pause()
            }
        }
        onDispose {
            permissionRequestInFlight = false
            registration.close()
        }
    }

    LaunchedEffect(session.status) {
        if (session.status == ConversationStatus.PROCESSING) {
            delay(900L)
            session = runCatching {
                session.completeProcessing(scriptedPostProcessing(session))
            }.getOrElse { error ->
                session.fail(
                    message = error.message ?: processingFailedMessage,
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
            title = { Text(stringResource(R.string.conversation_end_title)) },
            text = {
                Text(
                    if (hasCapturedUtterances) {
                        stringResource(R.string.conversation_end_with_utterances)
                    } else {
                        stringResource(R.string.conversation_end_without_utterances)
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConfirmation = false
                        if (hasCapturedUtterances) {
                            session = session.stopCapture(System.currentTimeMillis())
                        } else {
                            onClose()
                        }
                    },
                ) {
                    Text(if (hasCapturedUtterances) stringResource(R.string.conversation_end_and_review) else stringResource(R.string.conversation_end_without_review))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEndConfirmation = false }) { Text(stringResource(R.string.conversation_keep_talking)) }
            },
        )
    }

    if (showProcessingExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showProcessingExitConfirmation = false },
            title = { Text(stringResource(R.string.conversation_stop_processing_title)) },
            text = { Text(stringResource(R.string.conversation_stop_processing_body)) },
            confirmButton = {
                Button(onClick = onClose) { Text(stringResource(R.string.conversation_stop_and_return)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showProcessingExitConfirmation = false }) { Text(stringResource(R.string.conversation_continue_processing)) }
            },
        )
    }

    val acceptedActions = session.review?.actionCandidates.orEmpty()
        .filter { it.status == CandidateStatus.ACCEPTED }
    if (showActionConfirmation) {
        AlertDialog(
            onDismissRequest = { showActionConfirmation = false },
            title = { Text(stringResource(R.string.conversation_confirm_title)) },
            text = {
                val noItemsText = stringResource(R.string.conversation_confirm_none)
                val targetNames = acceptedActions.map { it.target.displayName() }
                Text(
                    acceptedActions.zip(targetNames).joinToString(separator = "\n") { (candidate, targetName) ->
                        "• ${candidate.text} → $targetName"
                    }.ifBlank { noItemsText },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        session = session.confirmApprovedActions()
                        showActionConfirmation = false
                    },
                ) { Text(stringResource(R.string.conversation_confirm)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showActionConfirmation = false }) { Text(stringResource(R.string.conversation_review_again)) }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF1B4035), ConversationInk)))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        CollapsedQuestHandle(stringResource(R.string.conversation_handle_today), Modifier.align(Alignment.CenterStart))
        CollapsedQuestHandle(stringResource(R.string.conversation_handle_next), Modifier.align(Alignment.CenterEnd))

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
                        selectedMode = it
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
                            session = session.renameParticipant(participantLabel.ifBlank { defaultParticipantLabel })
                                .start(System.currentTimeMillis())
                        } else if (canStartLive && speechEnvironment.isMicrophonePermissionGranted()) {
                            startLiveCapture()
                        } else if (canStartLive) {
                            permissionRequestInFlight = true
                            permissionRequestAttempted = true
                            permissionMessage = null
                            speechEnvironment.requestMicrophonePermission { granted ->
                                if (permissionRequestInFlight && canStartLive) {
                                    permissionRequestInFlight = false
                                    microphonePermissionGranted = granted
                                    if (granted) {
                                        startLiveCapture()
                                    } else {
                                        permissionMessage = UiText.of(R.string.conversation_permission_denied)
                                    }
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
                    onEnd = { session = session.stopCapture(System.currentTimeMillis()) },
                )
                ConversationStatus.PROCESSING -> ProcessingPanel()
                ConversationStatus.REVIEW -> Unit
                ConversationStatus.ERROR -> ErrorPanel(
                    message = session.error?.message?.let { localizedSpeechMessage(it) }.orEmpty(),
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
                    ConversationStatus.READY -> stringResource(R.string.conversation_status_ready)
                    ConversationStatus.LISTENING -> stringResource(R.string.conversation_status_listening)
                    ConversationStatus.PAUSED -> stringResource(R.string.conversation_status_paused)
                    ConversationStatus.PROCESSING -> stringResource(R.string.conversation_status_processing)
                    ConversationStatus.REVIEW -> stringResource(R.string.conversation_status_review)
                    ConversationStatus.ERROR -> stringResource(R.string.conversation_status_error)
                    ConversationStatus.CLOSED -> stringResource(R.string.conversation_status_closed)
                },
                color = if (listening) ListeningOrange else ConversationMint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
            )
        }
        Text(
            stringResource(R.string.conversation_mode_title),
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            if (inputMode == ConversationInputMode.SCRIPTED) stringResource(R.string.conversation_subtitle_scripted)
            else stringResource(R.string.conversation_subtitle_live_preview),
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
            stringResource(R.string.conversation_error_title),
            color = ListeningOrange,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            message.ifBlank { stringResource(R.string.conversation_error_fallback) },
            color = Color.White,
            fontSize = 14.sp,
            lineHeight = 21.sp,
        )
        Text(stringResource(R.string.conversation_input_off), color = ConversationMint, fontSize = 12.sp)
        if (canRetry) {
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.conversation_retry)) }
        }
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.conversation_back)) }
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
    permissionMessage: UiText?,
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
        Text(stringResource(R.string.conversation_setup), color = ConversationGold, fontSize = 12.sp, letterSpacing = 1.5.sp)
        Text(
            stringResource(R.string.conversation_setup_intro),
            color = Color.White,
            fontSize = 14.sp,
            lineHeight = 21.sp,
        )
        ProviderChoice(
            title = stringResource(R.string.conversation_provider_scripted_title),
            detail = stringResource(R.string.conversation_provider_scripted_detail),
            selected = inputMode == ConversationInputMode.SCRIPTED,
            enabled = true,
            testTag = "provider_scripted",
            onClick = { onInputModeChange(ConversationInputMode.SCRIPTED) },
        )
        ProviderChoice(
            title = stringResource(R.string.conversation_provider_live_title),
            detail = when {
                !liveSpeechEnabled -> stringResource(R.string.conversation_provider_live_disabled)
                !capability.available -> localizedSpeechMessage(capability.disclosure)
                else -> stringResource(R.string.conversation_provider_live_detail)
            },
            selected = inputMode == ConversationInputMode.LIVE_MICROPHONE,
            enabled = liveAvailable,
            testTag = "provider_live",
            onClick = { onInputModeChange(ConversationInputMode.LIVE_MICROPHONE) },
        )
        OutlinedTextField(
            value = participantLabel,
            onValueChange = onParticipantLabelChange,
            label = { Text(stringResource(R.string.conversation_participant_name_label)) },
            supportingText = { Text(stringResource(R.string.conversation_participant_name_support)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (inputMode == ConversationInputMode.LIVE_MICROPHONE) {
            Text(stringResource(R.string.conversation_first_speaker), color = ConversationMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeakerChoice(
                    label = participantLabel.ifBlank { stringResource(R.string.conversation_default_participant) },
                    selected = initialLiveSpeaker == Speaker.PARTICIPANT,
                    modifier = Modifier.weight(1f),
                    testTag = "speaker_participant",
                    onClick = { onInitialLiveSpeakerChange(Speaker.PARTICIPANT) },
                )
                SpeakerChoice(
                    label = stringResource(R.string.conversation_speaker_self),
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
                        stringResource(R.string.conversation_recognition_on_device)
                    } else {
                        stringResource(R.string.conversation_recognition_system)
                    },
                    color = if (capability.processingLocation == ProcessingLocation.ON_DEVICE) {
                        ConversationMint
                    } else {
                        ConversationGold
                    },
                    fontWeight = FontWeight.Bold,
                )
                Text(localizedSpeechMessage(capability.disclosure), color = ConversationMuted, fontSize = 12.sp, lineHeight = 18.sp)
                Text(
                    stringResource(R.string.conversation_source_only_notice),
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
                            stringResource(R.string.conversation_remote_consent),
                            color = Color.White,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
            permissionMessage?.let { message ->
                Text(
                    message.asString(),
                    color = ListeningOrange,
                    fontSize = 13.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
            if (permissionPermanentlyDenied) {
                Text(
                    stringResource(R.string.conversation_permission_settings_hint),
                    color = ConversationMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth().testTag("open_microphone_settings"),
                ) { Text(stringResource(R.string.conversation_open_app_settings)) }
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
                    permissionRequestInFlight -> stringResource(R.string.conversation_checking_permission)
                    inputMode == ConversationInputMode.LIVE_MICROPHONE -> stringResource(R.string.conversation_listen_first)
                    else -> stringResource(R.string.conversation_start_scripted)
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
            Text(pluralStringResource(R.plurals.conversation_utterance_count, session.utterances.size, session.utterances.size), color = ConversationMuted, fontSize = 12.sp)
        }
        if (session.utterances.isEmpty()) {
            Text(stringResource(R.string.conversation_add_first_hint), color = ConversationMuted)
        } else {
            session.utterances.takeLast(3).forEach { utterance ->
                UtteranceCard(
                    speaker = when (utterance.speaker) {
                        Speaker.SELF -> stringResource(R.string.conversation_speaker_self)
                        Speaker.PARTICIPANT -> session.participant.label
                        Speaker.UNKNOWN -> stringResource(R.string.conversation_speaker_unknown)
                    },
                    source = utterance.transcript,
                    translation = utterance.liveTranslation.orEmpty(),
                    provisional = true,
                )
            }
        }
        if (session.status == ConversationStatus.PAUSED) {
            Text(
                stringResource(R.string.conversation_paused_notice),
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
                Text(if (session.status == ConversationStatus.LISTENING) stringResource(R.string.conversation_pause) else stringResource(R.string.conversation_listen_again))
            }
            Button(
                onClick = onAddUtterance,
                enabled = session.status == ConversationStatus.LISTENING && session.hasMoreScriptedUtterances(),
                colors = ButtonDefaults.buttonColors(containerColor = ConversationMint, contentColor = ConversationInk),
                modifier = Modifier.weight(1.5f).testTag("next_utterance"),
            ) {
                Text(if (session.hasMoreScriptedUtterances()) stringResource(R.string.conversation_next_utterance) else stringResource(R.string.conversation_script_complete))
            }
        }
        OutlinedButton(
            onClick = onEnd,
            enabled = session.utterances.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("end_and_review"),
        ) {
            Text(stringResource(R.string.conversation_end_and_review), color = ListeningOrange, fontWeight = FontWeight.Bold)
        }
        if (session.utterances.isEmpty()) {
            Text(stringResource(R.string.conversation_add_one_to_review), color = ConversationMuted, fontSize = 12.sp)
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
            title = { Text(stringResource(R.string.conversation_finish_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.conversation_finish_body,
                        session.utterances.size,
                        session.utterances.size,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishConfirmation = false
                        controller.finish()
                    },
                ) { Text(stringResource(R.string.conversation_stop_input)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showFinishConfirmation = false }) { Text(stringResource(R.string.conversation_continue)) }
            },
        )
    }

    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmation = false },
            title = { Text(stringResource(R.string.conversation_close_title)) },
            text = {
                Text(
                    stringResource(R.string.conversation_close_body),
                )
            },
            confirmButton = {
                Button(onClick = onClose) { Text(stringResource(R.string.conversation_close_and_return)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDiscardConfirmation = false }) { Text(stringResource(R.string.conversation_continue)) }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF1B4035), ConversationInk)))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        CollapsedQuestHandle(stringResource(R.string.conversation_handle_today), Modifier.align(Alignment.CenterStart))
        CollapsedQuestHandle(stringResource(R.string.conversation_handle_next), Modifier.align(Alignment.CenterEnd))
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
                sourceReviewError?.let { message ->
                    Text(message, color = ListeningOrange, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("live_conversation_content"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "live-disclosure") {
                        ConversationCard {
                            Text(
                                if (captureState.capability.processingLocation == ProcessingLocation.ON_DEVICE) {
                                    stringResource(R.string.conversation_live_on_device)
                                } else {
                                    stringResource(R.string.conversation_live_system)
                                },
                                color = ConversationGold,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                localizedSpeechMessage(captureState.capability.disclosure),
                                color = ConversationMuted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            Text(
                                stringResource(R.string.conversation_privacy_notice, stringResource(R.string.app_name)),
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
                                    stringResource(R.string.conversation_confirmed_source),
                                    color = ConversationGold,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(pluralStringResource(R.plurals.conversation_line_count, session.utterances.size, session.utterances.size), color = ConversationMuted, fontSize = 12.sp)
                            }
                            if (session.utterances.isEmpty() && session.draftTranscript.isBlank()) {
                                Text(stringResource(R.string.conversation_none_confirmed), color = ConversationMuted)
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
                                        ?: stringResource(R.string.conversation_speaker_unknown),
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
            stringResource(R.string.conversation_mode_title),
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.conversation_subtitle_live),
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
                        stringResource(R.string.conversation_live_listening)
                    } else {
                        stringResource(R.string.conversation_live_processing)
                    },
                    color = if (captureState.microphoneActive) ListeningOrange else ConversationMint,
                    fontWeight = FontWeight.Bold,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { onPause() },
                        modifier = Modifier.weight(1f).testTag("live_pause"),
                    ) { Text(stringResource(R.string.conversation_pause)) }
                    Button(
                        onClick = onFinish,
                        modifier = Modifier.weight(1f).testTag("live_finish"),
                    ) { Text(stringResource(R.string.conversation_stop_input)) }
                }
            }

            ConversationSpeechPhase.BETWEEN_UTTERANCES -> if (captureState.utteranceLimitReached) {
                Text(
                    stringResource(R.string.conversation_live_limit, ConversationSession.MAX_UTTERANCES),
                    color = ConversationGold,
                    lineHeight = 20.sp,
                    modifier = Modifier.testTag("live_limit"),
                )
                Button(
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth().testTag("live_finish"),
                ) { Text(stringResource(R.string.conversation_stop_input)) }
            } else {
                Text(stringResource(R.string.conversation_live_between), color = ConversationMint)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpeakerChoice(
                        label = participantLabel,
                        selected = nextSpeaker == Speaker.PARTICIPANT,
                        modifier = Modifier.weight(1f),
                        testTag = "next_speaker_participant",
                        onClick = { onNextSpeakerChange(Speaker.PARTICIPANT) },
                    )
                    SpeakerChoice(
                        label = stringResource(R.string.conversation_speaker_self),
                        selected = nextSpeaker == Speaker.SELF,
                        modifier = Modifier.weight(1f),
                        testTag = "next_speaker_self",
                        onClick = { onNextSpeakerChange(Speaker.SELF) },
                    )
                }
                Button(
                    onClick = onBeginNext,
                    modifier = Modifier.fillMaxWidth().testTag("listen_next_utterance"),
                ) { Text(stringResource(R.string.conversation_listen_next)) }
                OutlinedButton(
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth().testTag("live_finish"),
                ) { Text(stringResource(R.string.conversation_stop_input)) }
            }

            ConversationSpeechPhase.PAUSED -> {
                Text(stringResource(R.string.conversation_live_paused), color = ConversationGold)
                Button(
                    onClick = { onResume() },
                    modifier = Modifier.fillMaxWidth().testTag("live_resume"),
                ) { Text(stringResource(R.string.conversation_back_to_waiting)) }
                OutlinedButton(
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth().testTag("live_finish"),
                ) { Text(stringResource(R.string.conversation_stop_input)) }
            }

            ConversationSpeechPhase.FINISHING_SEGMENT -> {
                Text(stringResource(R.string.conversation_live_finishing), color = ConversationGold)
                Text(stringResource(R.string.conversation_live_finishing_timeout), color = ConversationMuted, fontSize = 12.sp)
            }

            ConversationSpeechPhase.COMPLETE -> {
                Text(stringResource(R.string.conversation_live_ended), color = ConversationMint, fontWeight = FontWeight.Bold)
                Text(
                    pluralStringResource(R.plurals.conversation_live_complete_body, session.utterances.size, session.utterances.size),
                    color = Color.White,
                    lineHeight = 20.sp,
                )
                if (onSourceReview != null && session.utterances.isNotEmpty()) {
                    Button(onClick = { onSourceReview(session) }, modifier = Modifier.fillMaxWidth().testTag("live_source_review")) {
                        Text(stringResource(R.string.conversation_source_review_cta))
                    }
                }
                Button(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().testTag("live_done"),
                ) { Text(stringResource(R.string.conversation_back)) }
            }

            ConversationSpeechPhase.ERROR -> {
                Text(stringResource(R.string.conversation_live_error_title), color = ListeningOrange, fontWeight = FontWeight.Bold)
                Text(session.error?.message?.let { localizedSpeechMessage(it) }.orEmpty(), color = Color.White, lineHeight = 20.sp)
                if (session.utterances.isNotEmpty()) {
                    Text(pluralStringResource(R.plurals.conversation_live_error_kept, session.utterances.size, session.utterances.size), color = ConversationMint)
                }
                if (session.error?.severity == ConversationErrorSeverity.RECOVERABLE) {
                    Button(
                        onClick = { onRetry() },
                        modifier = Modifier.fillMaxWidth().testTag("live_retry"),
                    ) { Text(stringResource(R.string.conversation_back_to_waiting)) }
                }
                if (onSourceReview != null && session.utterances.isNotEmpty()) {
                    // The failed capture stays on this screen until the review has really been saved.
                    OutlinedButton(
                        onClick = { onSourceReview(session.stopAfterError(System.currentTimeMillis())) },
                        modifier = Modifier.fillMaxWidth().testTag("live_error_review"),
                    ) { Text(stringResource(R.string.conversation_live_error_review)) }
                }
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.conversation_back))
                }
            }

            ConversationSpeechPhase.OFF -> Text(stringResource(R.string.conversation_live_preparing), color = ConversationMuted)
            ConversationSpeechPhase.CLOSED -> Text(stringResource(R.string.conversation_live_ended), color = ConversationMuted)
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
            Text(if (final) stringResource(R.string.conversation_source_final) else stringResource(R.string.conversation_source_provisional), color = ConversationMuted, fontSize = 12.sp)
        }
        Text(source, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
        Text(stringResource(R.string.conversation_no_translation_adapter), color = ConversationMuted, fontSize = 12.sp)
    }
}

@Composable
private fun liveCaptureStatus(phase: ConversationSpeechPhase): String = stringResource(
    when (phase) {
        ConversationSpeechPhase.STARTING -> R.string.conversation_mic_preparing
        ConversationSpeechPhase.LISTENING -> R.string.conversation_mic_listening
        ConversationSpeechPhase.SPEAKING -> R.string.conversation_mic_speech
        ConversationSpeechPhase.PROCESSING_UTTERANCE -> R.string.conversation_mic_recognizing
        ConversationSpeechPhase.BETWEEN_UTTERANCES -> R.string.conversation_mic_ready
        ConversationSpeechPhase.PAUSED -> R.string.conversation_mic_paused
        ConversationSpeechPhase.FINISHING_SEGMENT -> R.string.conversation_mic_finishing
        ConversationSpeechPhase.COMPLETE -> R.string.conversation_mic_complete
        ConversationSpeechPhase.ERROR -> R.string.conversation_mic_error
        ConversationSpeechPhase.OFF -> R.string.conversation_mic_off
        ConversationSpeechPhase.CLOSED -> R.string.conversation_mic_closed
    },
)

@Composable
private fun ProcessingPanel() {
    ConversationCard {
        Text(stringResource(R.string.conversation_processing_title), color = ConversationGold, fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.conversation_processing_body),
            color = Color.White,
            lineHeight = 21.sp,
        )
        Text(stringResource(R.string.conversation_input_already_off), color = ConversationMint, fontSize = 13.sp)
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
                stringResource(R.string.conversation_translation_heading),
                color = ConversationGold,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            if (session.utterances.isEmpty()) {
                Text(stringResource(R.string.conversation_no_recognized), color = ConversationMuted, fontSize = 13.sp)
            }
        }
    }
    items(items = session.utterances, key = { it.id }) { utterance ->
        ConversationCard {
            EditableUtteranceCard(
                speaker = when (utterance.speaker) {
                    Speaker.SELF -> stringResource(R.string.conversation_speaker_self)
                    Speaker.PARTICIPANT -> session.participant.label
                    Speaker.UNKNOWN -> stringResource(R.string.conversation_speaker_unknown)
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
            EditableReviewSection(stringResource(R.string.conversation_summary), review.summary, onEditSummary)
            EditableReviewSection(stringResource(R.string.conversation_decisions), review.decisions, onEditDecision)
        }
    }
    item(key = "action-heading") {
        ConversationCard {
            Text(
                stringResource(R.string.conversation_action_heading),
                color = ConversationGold,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            if (review.actionCandidates.isEmpty()) {
                Text(stringResource(R.string.conversation_no_actions), color = ConversationMuted, fontSize = 13.sp)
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
                        if (session.approvedActionsConfirmed) stringResource(R.string.conversation_confirmed_done) else stringResource(R.string.conversation_confirm_final),
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (!allCandidatesDecided) {
                    Text(
                        stringResource(R.string.conversation_decide_all_first),
                        color = ConversationMuted,
                        fontSize = 12.sp,
                    )
                }
            }
            if (session.approvedActionsConfirmed) {
                Text(
                    pluralStringResource(
                        R.plurals.conversation_reviewed_count,
                        session.approvedExports().size,
                        session.approvedExports().size,
                    ),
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
                Text(stringResource(R.string.conversation_back), fontWeight = FontWeight.Bold)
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
    val accessibleCandidateName = stringResource(R.string.conversation_candidate_accessible, candidateNumber, text)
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
                label = stringResource(R.string.conversation_candidate_text_label, candidateNumber),
                maxLength = ConversationSession.MAX_ACTION_TEXT_LENGTH,
                onCommit = { onEditAction(candidateId, it) },
            )
            Text(
                stringResource(R.string.conversation_assignee, assignee.displayName(participantLabel)),
                color = Color.White,
                fontSize = 13.sp,
            )
            Text(
                stringResource(R.string.conversation_due, dueAt.displayDueAt()),
                color = Color.White,
                fontSize = 13.sp,
            )
            Text(
                stringResource(R.string.conversation_evidence_heading),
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
                        label = stringResource(R.string.conversation_select_quest),
                        accessibleCandidateName = accessibleCandidateName,
                        testTag = "action_${candidateId}_quest",
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        onDecision(candidateId, CandidateStatus.ACCEPTED, CandidateTarget.QUEST)
                    }
                    CandidateButton(
                        label = stringResource(R.string.conversation_select_tasks),
                        accessibleCandidateName = accessibleCandidateName,
                        testTag = "action_${candidateId}_tasks",
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        onDecision(candidateId, CandidateStatus.ACCEPTED, CandidateTarget.TASKS)
                    }
                    if (dueAt != null) {
                        CandidateButton(
                            label = stringResource(R.string.conversation_select_calendar),
                            accessibleCandidateName = accessibleCandidateName,
                            testTag = "action_${candidateId}_calendar",
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            onDecision(candidateId, CandidateStatus.ACCEPTED, CandidateTarget.CALENDAR)
                        }
                    } else {
                        Text(
                            stringResource(R.string.conversation_calendar_requires_due),
                            color = ConversationMuted,
                            fontSize = 12.sp,
                        )
                    }
                    val dismissLabel = stringResource(R.string.conversation_dismiss)
                    OutlinedButton(
                        onClick = { onDecision(candidateId, CandidateStatus.DISMISSED, null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("action_${candidateId}_dismiss")
                            .semantics { contentDescription = "$accessibleCandidateName: $dismissLabel" },
                    ) {
                        Text(dismissLabel, color = ConversationMuted)
                    }
                }
                CandidateStatus.ACCEPTED -> {
                    Text(
                        stringResource(R.string.conversation_selected_not_registered, target.displayName()),
                        color = ConversationMint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    val undoSelectionLabel = stringResource(R.string.conversation_undo_selection)
                    TextButton(
                        onClick = { onResetDecision(candidateId) },
                        modifier = Modifier
                            .testTag("action_${candidateId}_reset")
                            .semantics { contentDescription = "$accessibleCandidateName: $undoSelectionLabel" },
                    ) { Text(undoSelectionLabel) }
                }
                CandidateStatus.DISMISSED -> {
                    Text(stringResource(R.string.conversation_dismissed), color = ConversationMuted, fontSize = 12.sp)
                    val undoDismissDescription = stringResource(R.string.conversation_undo_dismiss_description)
                    TextButton(
                        onClick = { onResetDecision(candidateId) },
                        modifier = Modifier
                            .testTag("action_${candidateId}_reset")
                            .semantics { contentDescription = "$accessibleCandidateName: $undoDismissDescription" },
                    ) { Text(stringResource(R.string.conversation_restore)) }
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
        Text(stringResource(R.string.conversation_none), color = ConversationMuted, fontSize = 13.sp)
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
                if (provenance == FinalTranslationProvenance.USER_EDITED) stringResource(R.string.conversation_user_edited) else stringResource(R.string.conversation_full_context),
                color = ConversationMuted,
                fontSize = 12.sp,
            )
        }
        Text(source, color = Color.White, fontSize = 15.sp)
        EditableValueField(value = translation, label = stringResource(R.string.conversation_corrected_translation), onCommit = onEdit)
    }
}

internal fun reviewEditError(text: String, maxLength: Int? = null): UiText? = when {
    text.isBlank() -> UiText.of(R.string.conversation_edit_blank)
    maxLength != null && text.length > maxLength -> UiText.of(R.string.conversation_edit_too_long, maxLength)
    else -> null
}

@Composable
private fun EditableValueField(
    value: String,
    label: String,
    maxLength: Int? = null,
    onCommit: (String) -> Unit,
) {
    var draft by remember(value) { mutableStateOf(value) }
    val error = reviewEditError(draft, maxLength)
    OutlinedTextField(
        value = draft,
        onValueChange = { draft = it },
        label = { Text(label) },
        maxLines = 6,
        supportingText = if (draft != value) {
            { Text(error?.asString() ?: stringResource(R.string.conversation_apply_hint)) }
        } else {
            null
        },
        trailingIcon = if (draft != value) {
            {
                TextButton(enabled = error == null, onClick = { onCommit(draft.trim()) }) { Text(stringResource(R.string.conversation_apply)) }
            }
        } else {
            null
        },
        isError = error != null,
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
                if (provisional) stringResource(R.string.conversation_quick_translation) else stringResource(R.string.conversation_full_context),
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
    val collapsedDescription = stringResource(R.string.conversation_handle_collapsed_description, label)
    Column(
        modifier = modifier
            .width(42.dp)
            .background(ConversationPanel, RoundedCornerShape(14.dp))
            .padding(vertical = 18.dp, horizontal = 5.dp)
            .semantics { contentDescription = collapsedDescription },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label.take(1), color = ConversationGold, fontWeight = FontWeight.Black)
        Text(stringResource(R.string.conversation_handle_collapsed), color = ConversationMuted, fontSize = 10.sp, textAlign = TextAlign.Center)
    }
}

// Quest, Calendar, and Tasks are product destination names and stay untranslated.
@Composable
private fun CandidateTarget?.displayName(): String = when (this) {
    CandidateTarget.QUEST -> "Quest"
    CandidateTarget.CALENDAR -> "Calendar"
    CandidateTarget.TASKS -> "Tasks"
    null -> stringResource(R.string.conversation_target_unselected)
}

@Composable
private fun Speaker.displayName(participantLabel: String): String = when (this) {
    Speaker.SELF -> stringResource(R.string.conversation_speaker_self)
    Speaker.PARTICIPANT -> participantLabel
    Speaker.UNKNOWN -> stringResource(R.string.conversation_assignee_unknown)
}

@Composable
private fun Long?.displayDueAt(): String = this?.let { timestamp ->
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))
} ?: stringResource(R.string.conversation_due_unset)

/**
 * Speech layers keep stable message identifiers in conversation-core String fields
 * (disclosures and session errors). Known identifiers are shown in the app locale; any other
 * text, such as a platform error detail, is shown as-is.
 */
private val speechMessageResources: Map<String, Int> = mapOf(
    SCRIPTED_ONLY_DISCLOSURE to R.string.conversation_speech_scripted_only,
    AndroidSpeechRecognizerFactory.ON_DEVICE_DISCLOSURE to R.string.conversation_speech_disclosure_on_device,
    AndroidSpeechRecognizerFactory.MIXED_DISCLOSURE to R.string.conversation_speech_disclosure_mixed,
    AndroidSpeechRecognizerFactory.UNAVAILABLE_DISCLOSURE to R.string.conversation_speech_disclosure_unavailable,
    ConversationSpeechController.CAPABILITY_UNKNOWN_MESSAGE to R.string.conversation_speech_capability_unknown,
    ConversationSpeechController.RECOGNITION_UNSUPPORTED_MESSAGE to R.string.conversation_speech_unsupported,
    ConversationSpeechController.RECOGNITION_FAILED_MESSAGE to R.string.conversation_speech_failed,
    SegmentedSpeechRecognizerPort.CLOSED_MESSAGE to R.string.conversation_speech_error_closed,
    SegmentedSpeechRecognizerPort.UNAVAILABLE_MESSAGE to R.string.conversation_speech_error_unavailable,
    SegmentedSpeechRecognizerPort.ALREADY_ACTIVE_MESSAGE to R.string.conversation_speech_error_already_active,
    SegmentedSpeechRecognizerPort.PERMISSION_MESSAGE to R.string.conversation_speech_error_permission,
    SegmentedSpeechRecognizerPort.LANGUAGE_MESSAGE to R.string.conversation_speech_error_language,
    SegmentedSpeechRecognizerPort.NETWORK_MESSAGE to R.string.conversation_speech_error_network,
    SegmentedSpeechRecognizerPort.AUDIO_MESSAGE to R.string.conversation_speech_error_audio,
    SegmentedSpeechRecognizerPort.BUSY_MESSAGE to R.string.conversation_speech_error_busy,
    SegmentedSpeechRecognizerPort.TOO_MANY_REQUESTS_MESSAGE to R.string.conversation_speech_error_too_many_requests,
    SegmentedSpeechRecognizerPort.SERVICE_MESSAGE to R.string.conversation_speech_error_service,
    SegmentedSpeechRecognizerPort.GENERIC_MESSAGE to R.string.conversation_speech_error_generic,
    SegmentedSpeechRecognizerPort.SERVICE_START_MESSAGE to R.string.conversation_speech_error_service_start,
    SegmentedSpeechRecognizerPort.STOP_FAILURE_MESSAGE to R.string.conversation_speech_error_stop_failure,
)

@Composable
private fun localizedSpeechMessage(message: String): String =
    speechMessageResources[message]?.let { stringResource(it) } ?: message
