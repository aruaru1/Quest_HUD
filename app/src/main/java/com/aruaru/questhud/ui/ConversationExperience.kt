package com.aruaru.questhud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aruaru.questhud.conversation.CandidateStatus
import com.aruaru.questhud.conversation.CandidateTarget
import com.aruaru.questhud.conversation.ConversationSession
import com.aruaru.questhud.conversation.ConversationStatus
import com.aruaru.questhud.conversation.Speaker
import com.aruaru.questhud.conversation.appendNextScriptedUtterance
import com.aruaru.questhud.conversation.hasMoreScriptedUtterances
import com.aruaru.questhud.conversation.newScriptedConversation
import com.aruaru.questhud.conversation.scriptedPostProcessing
import kotlinx.coroutines.delay

private val ConversationInk = Color(0xFF071310)
private val ConversationPanel = Color(0xF0142B24)
private val ConversationMint = Color(0xFF70F7C2)
private val ConversationGold = Color(0xFFFFD166)
private val ConversationMuted = Color(0xFF9BB8AE)
private val ListeningOrange = Color(0xFFFF8A4C)

@Composable
fun ConversationExperience(onClose: () -> Unit) {
    var session by remember { mutableStateOf(newScriptedConversation()) }
    var participantLabel by remember { mutableStateOf(session.participant.label) }

    LaunchedEffect(session.status) {
        if (session.status == ConversationStatus.PROCESSING) {
            delay(900L)
            session = session.completeProcessing(scriptedPostProcessing(session))
        }
    }

    BackHandler(enabled = session.status != ConversationStatus.READY) {
        when (session.status) {
            ConversationStatus.LISTENING,
            ConversationStatus.PAUSED,
            ConversationStatus.PROCESSING,
            -> Unit
            else -> onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF1B4035), ConversationInk)))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        CollapsedQuestHandle("TODAY", Modifier.align(Alignment.CenterStart))
        CollapsedQuestHandle("NEXT", Modifier.align(Alignment.CenterEnd))

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.72f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConversationHeader(session)
            when (session.status) {
                ConversationStatus.READY -> ConversationSetup(
                    participantLabel = participantLabel,
                    onParticipantLabelChange = { participantLabel = it.take(40) },
                    onStart = {
                        session = session.renameParticipant(participantLabel.ifBlank { "행인1" })
                            .start(System.currentTimeMillis())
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
                ConversationStatus.REVIEW -> ConversationReviewPanel(
                    session = session,
                    onDecision = { id, decision, target ->
                        session = session.reviewAction(id, decision, target)
                    },
                    onDone = onClose,
                )
                ConversationStatus.CLOSED -> onClose()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ConversationHeader(session: ConversationSession) {
    val listening = session.status == ConversationStatus.LISTENING
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
                    ConversationStatus.CLOSED -> "CLOSED"
                },
                color = if (listening) ListeningOrange else ConversationMint,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
            )
        }
        Text("CONVERSATION MODE", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
        Text(
            "JA → KO · SCRIPTED PROVIDER · NO MICROPHONE",
            color = ConversationMuted,
            fontSize = 10.sp,
            letterSpacing = 1.1.sp,
        )
    }
}

@Composable
private fun ConversationSetup(
    participantLabel: String,
    onParticipantLabelChange: (String) -> Unit,
    onStart: () -> Unit,
) {
    ConversationCard {
        Text("SETUP", color = ConversationGold, fontSize = 11.sp, letterSpacing = 1.5.sp)
        Text(
            "This validation uses fixed Japanese utterances and local scripted Korean translations. It opens no microphone or network connection.",
            color = Color.White,
            fontSize = 14.sp,
            lineHeight = 21.sp,
        )
        OutlinedTextField(
            value = participantLabel,
            onValueChange = onParticipantLabelChange,
            label = { Text("Participant label") },
            supportingText = { Text("Manual label only · no identity matching") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(containerColor = ConversationMint, contentColor = ConversationInk),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("START SCRIPTED CONVERSATION", fontWeight = FontWeight.Bold)
        }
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
            Text("${session.utterances.size} UTTERANCES", color = ConversationMuted, fontSize = 10.sp)
        }
        if (session.utterances.isEmpty()) {
            Text("Add the first scripted utterance to exercise the live transcript flow.", color = ConversationMuted)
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
            Text("Input is paused. No scripted or microphone input is accepted.", color = ConversationGold, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onPauseResume,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (session.status == ConversationStatus.LISTENING) "PAUSE" else "RESUME")
            }
            Button(
                onClick = onAddUtterance,
                enabled = session.status == ConversationStatus.LISTENING && session.hasMoreScriptedUtterances(),
                colors = ButtonDefaults.buttonColors(containerColor = ConversationMint, contentColor = ConversationInk),
                modifier = Modifier.weight(1.5f),
            ) {
                Text(if (session.hasMoreScriptedUtterances()) "NEXT UTTERANCE" else "SCRIPT COMPLETE")
            }
        }
        OutlinedButton(onClick = onEnd, modifier = Modifier.fillMaxWidth()) {
            Text("END AND REVIEW", color = ListeningOrange, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ProcessingPanel() {
    ConversationCard {
        Text("FULL-CONTEXT PASS", color = ConversationGold, fontWeight = FontWeight.Bold)
        Text(
            "The scripted post-processor is correcting translations and generating summary, decisions, and action candidates.",
            color = Color.White,
            lineHeight = 21.sp,
        )
        Text("Capture is already stopped.", color = ConversationMint, fontSize = 12.sp)
    }
}

@Composable
private fun ConversationReviewPanel(
    session: ConversationSession,
    onDecision: (String, CandidateStatus, CandidateTarget?) -> Unit,
    onDone: () -> Unit,
) {
    val review = requireNotNull(session.review)
    ConversationCard {
        Text("CORRECTED TRANSLATIONS", color = ConversationGold, fontWeight = FontWeight.Bold)
        session.utterances.forEach { utterance ->
            UtteranceCard(
                speaker = when (utterance.speaker) {
                    Speaker.SELF -> "나"
                    Speaker.PARTICIPANT -> session.participant.label
                    Speaker.UNKNOWN -> "화자 미확정"
                },
                source = utterance.transcript,
                translation = utterance.finalTranslation ?: utterance.liveTranslation.orEmpty(),
                provisional = false,
            )
        }
    }
    ConversationCard {
        ReviewSection("SUMMARY", review.summary)
        ReviewSection("DECISIONS", review.decisions)
    }
    ConversationCard {
        Text("ACTION CANDIDATES", color = ConversationGold, fontWeight = FontWeight.Bold)
        review.actionCandidates.forEach { candidate ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .border(1.dp, ConversationMuted.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(candidate.text, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(
                    "Evidence · ${candidate.evidenceUtteranceIds.joinToString()}",
                    color = ConversationMuted,
                    fontSize = 10.sp,
                )
                when (candidate.status) {
                    CandidateStatus.SUGGESTED -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CandidateButton("QUEST", Modifier.weight(1f)) {
                                onDecision(candidate.id, CandidateStatus.ACCEPTED, CandidateTarget.QUEST)
                            }
                            CandidateButton("CALENDAR", Modifier.weight(1f)) {
                                onDecision(candidate.id, CandidateStatus.ACCEPTED, CandidateTarget.CALENDAR)
                            }
                            CandidateButton("TASKS", Modifier.weight(1f)) {
                                onDecision(candidate.id, CandidateStatus.ACCEPTED, CandidateTarget.TASKS)
                            }
                        }
                        OutlinedButton(
                            onClick = { onDecision(candidate.id, CandidateStatus.DISMISSED, null) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("DISMISS", color = ConversationMuted)
                        }
                    }
                    CandidateStatus.ACCEPTED -> Text(
                        "APPROVED FOR ${candidate.target} · NOT PUBLISHED IN THIS PROTOTYPE",
                        color = ConversationMint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    CandidateStatus.DISMISSED -> Text("DISMISSED", color = ConversationMuted, fontSize = 10.sp)
                }
            }
        }
        Button(
            onClick = onDone,
            colors = ButtonDefaults.buttonColors(containerColor = ConversationMint, contentColor = ConversationInk),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("RETURN TO QUESTS", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CandidateButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Text(label, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun ReviewSection(title: String, lines: List<String>) {
    Text(title, color = ConversationGold, fontWeight = FontWeight.Bold)
    lines.forEach { Text("• $it", color = Color.White, fontSize = 13.sp, lineHeight = 19.sp) }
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
            Text(speaker, color = ConversationMint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(if (provisional) "LIVE / PROVISIONAL" else "FULL-CONTEXT", color = ConversationMuted, fontSize = 8.sp)
        }
        Text(source, color = Color.White, fontSize = 14.sp)
        Text(translation, color = ConversationGold, fontSize = 13.sp)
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
            .padding(vertical = 18.dp, horizontal = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label.take(1), color = ConversationGold, fontWeight = FontWeight.Black)
        Text("QUESTS\nCOLLAPSED", color = ConversationMuted, fontSize = 7.sp, textAlign = TextAlign.Center)
    }
}
