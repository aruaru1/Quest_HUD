package com.aruaru.questhud.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.SpatialRow
import androidx.xr.compose.subspace.layout.SpatialArrangement
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.width
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestHudState
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.SyncStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

private val Ink = Color(0xFF071310)
private val Panel = Color(0xE6162A24)
private val Mint = Color(0xFF70F7C2)
private val Gold = Color(0xFFFFD166)
private val Muted = Color(0xFF9BB8AE)

@Composable
fun QuestHudApp(
    stateFlow: StateFlow<QuestHudState>,
    onComplete: (String) -> Unit,
    onConnectGoogle: () -> Unit,
    onRewardConsumed: () -> Unit,
) {
    val state by stateFlow.collectAsState()
    MaterialTheme {
        if (LocalSpatialCapabilities.current.isContent3dEnabled) {
            SpatialQuestHud(state, onComplete, onConnectGoogle)
        } else {
            FlatQuestHud(state, onComplete, onConnectGoogle)
        }
        RewardOverlay(state.rewardQuest, onRewardConsumed)
    }
}

@Composable
private fun SpatialQuestHud(
    state: QuestHudState,
    onComplete: (String) -> Unit,
    onConnectGoogle: () -> Unit,
) {
    val active = state.quests.filterNot { it.completed }
    Subspace {
        SpatialRow(horizontalArrangement = SpatialArrangement.spacedBy(28.dp)) {
            SpatialPanel(SubspaceModifier.width(360.dp).height(560.dp)) {
                QuestPanel("TODAY", active.take(2), onComplete, Modifier.fillMaxSize())
            }
            SpatialPanel(SubspaceModifier.width(520.dp).height(320.dp)) {
                CenterPanel(state, onConnectGoogle, Modifier.fillMaxSize())
            }
            SpatialPanel(SubspaceModifier.width(360.dp).height(560.dp)) {
                QuestPanel("NEXT", active.drop(2), onComplete, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun FlatQuestHud(
    state: QuestHudState,
    onComplete: (String) -> Unit,
    onConnectGoogle: () -> Unit,
) {
    val active = state.quests.filterNot { it.completed }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF18362D), Ink)))
            .padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuestPanel("TODAY", active.take(2), onComplete, Modifier.weight(0.9f).fillMaxHeight())
        CenterPanel(state, onConnectGoogle, Modifier.weight(1.3f))
        QuestPanel("NEXT", active.drop(2), onComplete, Modifier.weight(0.9f).fillMaxHeight())
    }
}

@Composable
private fun CenterPanel(
    state: QuestHudState,
    onConnectGoogle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(Panel, RoundedCornerShape(28.dp))
            .border(1.dp, Mint.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("QUEST HUD", color = Muted, fontSize = 12.sp, letterSpacing = 3.sp)
        Spacer(Modifier.height(16.dp))
        DirectionBar(state)
        Spacer(Modifier.height(22.dp))
        Text(
            text = state.direction.destination,
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        SyncLine(state.syncStatus, state.syncMessage)
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onConnectGoogle,
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
        ) {
            Text(if (state.syncStatus == SyncStatus.CONNECTED) "SYNC AGAIN" else "CONNECT GOOGLE")
        }
    }
}

@Composable
private fun DirectionBar(state: QuestHudState) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("W", color = Muted, fontSize = 16.sp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("▲", color = Gold, fontSize = 20.sp)
            Text(
                "${state.direction.heading}  ${state.direction.degrees}°",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text("N", color = Muted, fontSize = 16.sp)
        Box(
            Modifier
                .background(Mint.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text("${state.direction.distanceMeters} m", color = Mint, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun QuestPanel(
    title: String,
    quests: List<Quest>,
    onComplete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(Panel, RoundedCornerShape(28.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(title, color = Mint, fontSize = 12.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
        Text("ACTIVE QUESTS", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        if (quests.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("All clear", color = Muted)
            }
        } else {
            quests.forEach { quest -> QuestCard(quest, onComplete) }
        }
    }
}

@Composable
private fun QuestCard(quest: Quest, onComplete: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.055f), RoundedCornerShape(18.dp))
            .clickable { onComplete(quest.id) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(30.dp)
                .border(2.dp, sourceColor(quest.source), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("✓", color = sourceColor(quest.source), fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(quest.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text("${quest.timeLabel} · ${quest.source.name}", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SyncLine(status: SyncStatus, message: String) {
    val color = when (status) {
        SyncStatus.CONNECTED -> Mint
        SyncStatus.ERROR -> Color(0xFFFF8A80)
        SyncStatus.CONNECTING -> Gold
        SyncStatus.DEMO -> Muted
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(message, color = color, fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center)
    }
}

@Composable
private fun RewardOverlay(quest: Quest?, onConsumed: () -> Unit) {
    AnimatedVisibility(
        visible = quest != null,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        val progress by animateFloatAsState(
            targetValue = if (quest == null) 0f else 1f,
            animationSpec = tween(700),
            label = "reward",
        )
        LaunchedEffect(quest?.id) {
            if (quest != null) {
                delay(1_100)
                onConsumed()
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(220.dp)) {
                val radius = size.minDimension * (0.18f + progress * 0.32f)
                drawCircle(Mint.copy(alpha = 1f - progress * 0.75f), radius, style = Stroke(8f, cap = StrokeCap.Round))
                repeat(12) { index ->
                    val angle = Math.toRadians((index * 30).toDouble())
                    val end = Offset(
                        center.x + kotlin.math.cos(angle).toFloat() * radius,
                        center.y + kotlin.math.sin(angle).toFloat() * radius,
                    )
                    drawLine(Gold.copy(alpha = 1f - progress * 0.6f), center, end, strokeWidth = 4f)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("QUEST COMPLETE", color = Gold, fontSize = 15.sp, letterSpacing = 3.sp)
                Text(quest?.title.orEmpty(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun sourceColor(source: QuestSource): Color = when (source) {
    QuestSource.LOCAL -> Gold
    QuestSource.CALENDAR -> Color(0xFF8AB4F8)
    QuestSource.TASKS -> Mint
}
