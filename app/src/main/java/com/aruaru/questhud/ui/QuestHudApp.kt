package com.aruaru.questhud.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialColumn
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.SpatialRow
import androidx.xr.compose.subspace.layout.SpatialArrangement
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.width
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.ConversationSpeechEnvironment
import com.aruaru.questhud.conversation.ExperienceMode
import com.aruaru.questhud.conversation.SourceReviewWorkspace
import com.aruaru.questhud.model.DirectionHud
import com.aruaru.questhud.model.NavigationStatus
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestIdentity
import com.aruaru.questhud.model.QuestHudState
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.SyncStatus
import com.aruaru.questhud.model.TaskListFilterOption
import com.aruaru.questhud.model.filterQuestsByTaskList
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.model.nextTaskListFilter
import com.aruaru.questhud.model.questSections
import com.aruaru.questhud.reader.ReaderClip
import com.aruaru.questhud.reader.ReaderStore
import com.aruaru.questhud.reader.ReaderTouchSurface
import com.aruaru.questhud.reader.SpatialReader
import com.aruaru.questhud.reader.TransparentSpatialReader
import com.aruaru.questhud.reader.next
import com.aruaru.questhud.reader.sampleParagraphs
import com.aruaru.questhud.skin.CompassSkinBitmapLoadResult
import com.aruaru.questhud.skin.CompassSkinBitmapLoader
import com.aruaru.questhud.skin.CompassSkinBitmapRequest
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

private val Ink = Color(0xFF071310)
private val Panel = Color(0xE6162A24)
private val Ribbon = Color(0x180A1512)
private val Mint = Color(0xFF70F7C2)
private val Gold = Color(0xFFFFD166)
private val Muted = Color(0xFF9BB8AE)
private const val COMPASS_HALF_SPAN = 60
private val compassSkinBitmapLoader = CompassSkinBitmapLoader()

@Composable
fun QuestHudApp(
    stateFlow: StateFlow<QuestHudState>,
    onComplete: (QuestIdentity) -> Unit,
    onNavigate: (Quest) -> Unit,
    onCancelNavigation: () -> Unit,
    onConnectGoogle: () -> Unit,
    onEnableLocation: () -> Unit,
    compassSkinPath: String?,
    compassSkinRevision: Long,
    compassSkinMessage: String,
    onChooseCompassSkin: () -> Unit,
    onResetCompassSkin: () -> Unit,
    onRewardConsumed: () -> Unit,
    experienceCoordinator: ConversationModeCoordinator,
    speechEnvironment: ConversationSpeechEnvironment,
    sourceWorkspace: SourceReviewWorkspace,
) {
    val state by stateFlow.collectAsState()
    val localState by sourceWorkspace.state.collectAsState()
    val localStorageMessage = if (localState.storageError || (localState.storageBlocked && !localState.busy))
        "로컬 저장 오류 · 원문 입력에서 확인" else null
    val experienceState by experienceCoordinator.state.collectAsState()
    val readerStore = remember(experienceState.readerClip?.id) { ReaderStore() }
    val modeStateHolder = rememberSaveableStateHolder()
    androidx.compose.material3.MaterialTheme {
        val spatialContentEnabled = LocalSpatialCapabilities.current.isContent3dEnabled
        modeStateHolder.SaveableStateProvider(experienceState.mode.name) {
            if (experienceState.mode == ExperienceMode.READER) {
            ReaderExperience(
                store = readerStore,
                clip = experienceState.readerClip,
                onClose = experienceCoordinator::closeReader,
            )
            } else if (experienceState.mode == ExperienceMode.CONVERSATION) {
                SourceReviewExperience(
                    workspace = sourceWorkspace,
                    coordinator = experienceCoordinator,
                    speechEnvironment = speechEnvironment,
                    liveSpeechEnabled = !spatialContentEnabled,
                    onClose = experienceCoordinator::closeConversation,
                )
            } else {
                val openReader = {
                    experienceCoordinator.openReader()
                    Unit
                }
                val openConversation = {
                    experienceCoordinator.openConversation()
                    Unit
                }
                if (spatialContentEnabled) {
                    SpatialQuestHud(
                        state,
                        onComplete,
                        onNavigate,
                        onCancelNavigation,
                        onConnectGoogle,
                        onEnableLocation,
                        openReader,
                        openConversation,
                        compassSkinPath,
                        compassSkinRevision,
                        compassSkinMessage,
                        onChooseCompassSkin,
                        onResetCompassSkin,
                        localStorageMessage,
                    )
                } else {
                    FlatQuestHud(
                        state,
                        onComplete,
                        onNavigate,
                        onCancelNavigation,
                        onConnectGoogle,
                        onEnableLocation,
                        openReader,
                        openConversation,
                        compassSkinPath,
                        compassSkinRevision,
                        compassSkinMessage,
                        onChooseCompassSkin,
                        onResetCompassSkin,
                        localStorageMessage,
                    )
                }
                RewardOverlay(state.rewardQuest, onRewardConsumed)
            }
        }
    }
}

@Composable
private fun SpatialQuestHud(
    state: QuestHudState,
    onComplete: (QuestIdentity) -> Unit,
    onNavigate: (Quest) -> Unit,
    onCancelNavigation: () -> Unit,
    onConnectGoogle: () -> Unit,
    onEnableLocation: () -> Unit,
    onOpenReader: () -> Unit,
    onOpenConversation: () -> Unit,
    compassSkinPath: String?,
    compassSkinRevision: Long,
    compassSkinMessage: String,
    onChooseCompassSkin: () -> Unit,
    onResetCompassSkin: () -> Unit,
    localStorageMessage: String?,
) {
    val taskListOptions = state.taskLists
    var selectedTaskListId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(taskListOptions.map { it.id }) {
        if (selectedTaskListId != null && taskListOptions.none { it.id == selectedTaskListId }) {
            selectedTaskListId = null
        }
    }
    val sections = questSections(
        filterQuestsByTaskList(state.quests, selectedTaskListId),
        LocalDate.now().toEpochDay(),
    )
    var leftExpanded by rememberSaveable { mutableStateOf(false) }
    var rightExpanded by rememberSaveable { mutableStateOf(false) }
    val leftWidth by animateDpAsState(if (leftExpanded) 360.dp else 220.dp, label = "left drawer width")
    val rightWidth by animateDpAsState(if (rightExpanded) 360.dp else 220.dp, label = "right drawer width")
    Subspace {
        SpatialColumn(verticalArrangement = SpatialArrangement.spacedBy(34.dp)) {
            SpatialPanel(SubspaceModifier.width(1040.dp).height(90.dp)) {
                CompassRibbon(state.direction, compassSkinPath, compassSkinRevision, Modifier.fillMaxSize())
            }
            SpatialRow(horizontalArrangement = SpatialArrangement.spacedBy(480.dp)) {
                SpatialPanel(SubspaceModifier.width(leftWidth).height(if (leftExpanded) 520.dp else 330.dp)) {
                    QuestDrawer(
                        title = "TODAY",
                        quests = sections.today,
                        onComplete = onComplete,
                        onNavigate = onNavigate,
                        activeNavigationQuestIdentity = state.activeNavigationQuestIdentity,
                        side = DrawerSide.LEFT,
                        expanded = leftExpanded,
                        onExpandedChange = { leftExpanded = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                SpatialPanel(SubspaceModifier.width(rightWidth).height(if (rightExpanded) 520.dp else 330.dp)) {
                    QuestDrawer(
                        title = "NEXT",
                        quests = sections.next,
                        onComplete = onComplete,
                        onNavigate = onNavigate,
                        activeNavigationQuestIdentity = state.activeNavigationQuestIdentity,
                        side = DrawerSide.RIGHT,
                        expanded = rightExpanded,
                        onExpandedChange = { rightExpanded = it },
                        modifier = Modifier.fillMaxSize(),
                        footer = {
                            IntegrationControls(
                                state,
                                onConnectGoogle,
                                onEnableLocation,
                                onCancelNavigation,
                                onOpenReader,
                                onOpenConversation,
                                taskListFilterLabel(taskListOptions, selectedTaskListId),
                                taskListOptions.size > 1,
                                {
                                    selectedTaskListId = nextTaskListFilter(selectedTaskListId, taskListOptions)
                                },
                                compassSkinMessage,
                                compassSkinPath != null,
                                onChooseCompassSkin,
                                onResetCompassSkin,
                                localStorageMessage,
                            )
                        },
                    )
                }
            }
            SpatialRow(horizontalArrangement = SpatialArrangement.spacedBy(0.dp)) {
                SpatialPanel(SubspaceModifier.width(138.dp).height(138.dp)) {
                    MiniMap(state.direction, Modifier.fillMaxSize())
                }
                SpatialPanel(SubspaceModifier.width(900.dp).height(1.dp)) {
                    Spacer(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun FlatQuestHud(
    state: QuestHudState,
    onComplete: (QuestIdentity) -> Unit,
    onNavigate: (Quest) -> Unit,
    onCancelNavigation: () -> Unit,
    onConnectGoogle: () -> Unit,
    onEnableLocation: () -> Unit,
    onOpenReader: () -> Unit,
    onOpenConversation: () -> Unit,
    compassSkinPath: String?,
    compassSkinRevision: Long,
    compassSkinMessage: String,
    onChooseCompassSkin: () -> Unit,
    onResetCompassSkin: () -> Unit,
    localStorageMessage: String?,
) {
    val taskListOptions = state.taskLists
    var selectedTaskListId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(taskListOptions.map { it.id }) {
        if (selectedTaskListId != null && taskListOptions.none { it.id == selectedTaskListId }) {
            selectedTaskListId = null
        }
    }
    val sections = questSections(
        filterQuestsByTaskList(state.quests, selectedTaskListId),
        LocalDate.now().toEpochDay(),
    )
    var leftExpanded by rememberSaveable { mutableStateOf(false) }
    var rightExpanded by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF18362D), Ink)))
            .padding(18.dp),
    ) {
        val compactLayout = maxWidth < 720.dp
        val collapsedWidth = minOf(214.dp, (maxWidth - 12.dp) / 2)
        val expandedWidth = minOf(350.dp, maxWidth)
        val footerHeight = if (maxHeight < 500.dp || maxWidth < 390.dp) 96.dp else 152.dp
        val availablePanelHeight = (maxHeight - 84.dp - footerHeight).coerceAtLeast(96.dp)
        val collapsedHeight = minOf(300.dp, availablePanelHeight)
        val expandedHeight = minOf(500.dp, availablePanelHeight)
        LaunchedEffect(compactLayout) {
            if (compactLayout && leftExpanded && rightExpanded) leftExpanded = false
        }
        val leftWidth by animateDpAsState(
            if (leftExpanded) expandedWidth else collapsedWidth,
            label = "left drawer width",
        )
        val rightWidth by animateDpAsState(
            if (rightExpanded) expandedWidth else collapsedWidth,
            label = "right drawer width",
        )
        CompassRibbon(
            state.direction,
            compassSkinPath,
            compassSkinRevision,
            Modifier.align(Alignment.TopCenter).fillMaxWidth(0.72f).height(78.dp),
        )
        if (!compactLayout || !rightExpanded) QuestDrawer(
            title = "TODAY",
            quests = sections.today,
            onComplete = onComplete,
            onNavigate = onNavigate,
            activeNavigationQuestIdentity = state.activeNavigationQuestIdentity,
            side = DrawerSide.LEFT,
            expanded = leftExpanded,
            onExpandedChange = {
                leftExpanded = it
                if (compactLayout && it) rightExpanded = false
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 84.dp)
                .width(leftWidth)
                .height(if (leftExpanded) expandedHeight else collapsedHeight),
        )
        // Keep the right drawer visible during the first compact frame even if both drawers
        // were expanded before a window resize; the effect above then normalizes the state.
        if (!compactLayout || !leftExpanded || (leftExpanded && rightExpanded)) QuestDrawer(
            title = "NEXT",
            quests = sections.next,
            onComplete = onComplete,
            onNavigate = onNavigate,
            activeNavigationQuestIdentity = state.activeNavigationQuestIdentity,
            side = DrawerSide.RIGHT,
            expanded = rightExpanded,
            onExpandedChange = {
                rightExpanded = it
                if (compactLayout && it) leftExpanded = false
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 84.dp)
                .width(rightWidth)
                .height(if (rightExpanded) expandedHeight else collapsedHeight),
                footer = {
                    IntegrationControls(
                        state,
                        onConnectGoogle,
                        onEnableLocation,
                        onCancelNavigation,
                        onOpenReader,
                        onOpenConversation,
                        taskListFilterLabel(taskListOptions, selectedTaskListId),
                        taskListOptions.size > 1,
                        {
                            selectedTaskListId = nextTaskListFilter(selectedTaskListId, taskListOptions)
                        },
                        compassSkinMessage,
                        compassSkinPath != null,
                        onChooseCompassSkin,
                        onResetCompassSkin,
                        localStorageMessage,
                    )
                },
        )
        MiniMap(
            direction = state.direction,
            modifier = Modifier.align(Alignment.BottomStart).size(if (footerHeight == 96.dp) 80.dp else 136.dp),
        )
        Button(
            onClick = onOpenConversation,
            modifier = Modifier.align(Alignment.BottomEnd)
                .width(minOf(210.dp, (maxWidth - 96.dp).coerceAtLeast(120.dp))).testTag("open_source_review"),
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
        ) { Text(localStorageMessage ?: "원문에서 할 일 만들기", fontSize = 12.sp) }
    }
}

@Composable
private fun ReaderExperience(
    store: ReaderStore,
    clip: ReaderClip?,
    onClose: () -> Unit,
) {
    val state by store.state.collectAsState()
    val isSpatial = LocalSpatialCapabilities.current.isContent3dEnabled
    val paragraphs = remember(clip) { clip?.toReaderParagraphs() ?: sampleParagraphs }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isSpatial) Color.Transparent else Ink),
    ) {
        if (isSpatial) {
            TransparentSpatialReader(
                state = state,
                paragraphs = paragraphs,
                onAutoAdvance = store::advance,
            )
        } else {
            SpatialReader(
                state = state,
                paragraphs = paragraphs,
                modifier = Modifier.fillMaxSize(),
                backgroundColor = Ink,
                onAutoAdvance = store::advance,
            )
        }

        ReaderTouchSurface(
            onDrag = store::drag,
            onZoom = store::adjustFontScale,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("SPATIAL READER", color = Mint, fontSize = 11.sp, letterSpacing = 2.5.sp)
            Text(
                clip?.title ?: "Sample reader",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sourceLabel = listOfNotNull(clip?.sourceApp, clip?.sourceUrl).joinToString(" · ")
            sourceLabel.takeIf(String::isNotEmpty)?.let {
                Text(
                    it,
                    color = Muted,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(0.72f),
                    textAlign = TextAlign.Center,
                )
            }
            Text("Drag to move · pinch to scale", color = Muted, fontSize = 10.sp)
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .fillMaxWidth(0.82f)
                .clip(RoundedCornerShape(22.dp))
                .background(Panel)
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onClose) {
                Text("QUESTS", color = Gold, fontSize = 10.sp)
            }
            Button(
                onClick = { store.setMode(state.mode.next()) },
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                modifier = Modifier.weight(1f),
            ) {
                Text(state.mode.label.uppercase(), fontSize = 10.sp, maxLines = 1)
            }
            OutlinedButton(onClick = store::togglePlaying) {
                Text(if (state.playing) "PAUSE" else "PLAY", color = Color.White, fontSize = 10.sp)
            }
            OutlinedButton(onClick = { store.adjustDepth(-0.1f) }) {
                Text("DEPTH −", color = Muted, fontSize = 10.sp)
            }
            OutlinedButton(onClick = { store.adjustDepth(0.1f) }) {
                Text("DEPTH +", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun CompassRibbon(
    direction: DirectionHud,
    skinPath: String?,
    skinRevision: Long,
    modifier: Modifier = Modifier,
) {
    var renderWidth by remember { mutableIntStateOf(0) }
    var renderHeight by remember { mutableIntStateOf(0) }
    var loadedSkin by remember { mutableStateOf<CompassSkinBitmapLoadResult.Loaded?>(null) }
    LaunchedEffect(skinPath, skinRevision, renderWidth, renderHeight) {
        val requestPath = skinPath
        if (requestPath == null || renderWidth <= 0 || renderHeight <= 0) {
            loadedSkin = null
            return@LaunchedEffect
        }
        loadedSkin = compassSkinBitmapLoader.load(
            CompassSkinBitmapRequest(
                file = File(requestPath),
                revision = skinRevision,
                targetWidthPx = renderWidth,
                targetHeightPx = renderHeight,
            ),
        ) as? CompassSkinBitmapLoadResult.Loaded
    }
    DisposableEffect(loadedSkin) {
        val current = loadedSkin
        onDispose { current?.bitmap?.recycle() }
    }
    BoxWithConstraints(
        modifier = modifier
            .onSizeChanged { size ->
                renderWidth = size.width
                renderHeight = size.height
            }
            .clip(RoundedCornerShape(10.dp))
            .background(Ribbon)
            .border(1.dp, Color.White.copy(alpha = 0.055f), RoundedCornerShape(10.dp)),
    ) {
        loadedSkin?.let { skin ->
            Image(
                bitmap = skin.bitmap.asImageBitmap(),
                contentDescription = "Custom compass skin",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                alpha = 0.92f,
            )
        }

        val tickStep = 10
        Row(
            Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            for (offset in -COMPASS_HALF_SPAN..COMPASS_HALF_SPAN step tickStep) {
                val bearing = normalizeDegrees(direction.degrees + offset)
                val cardinal = compassLabel(bearing)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = cardinal ?: if (bearing % 30 == 0) bearing.toString() else "",
                        color = if (offset == 0) Color.White else Muted,
                        fontSize = if (cardinal != null) 14.sp else 10.sp,
                        fontWeight = if (cardinal != null) FontWeight.Bold else FontWeight.Medium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Canvas(Modifier.width(2.dp).height(if (bearing % 30 == 0) 16.dp else 9.dp)) {
                        drawLine(
                            color = if (offset == 0) Color.White else Muted.copy(alpha = 0.8f),
                            start = Offset(size.width / 2f, 0f),
                            end = Offset(size.width / 2f, size.height),
                            strokeWidth = size.width,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }

        Canvas(Modifier.align(Alignment.TopCenter).padding(top = 5.dp).width(24.dp).height(30.dp)) {
            drawLine(Gold, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 4f)
            drawCircle(Gold, 5f, Offset(size.width / 2f, size.height))
        }

        val relative = relativeBearingDegrees(direction.degrees, direction.targetBearingDegrees)
        val marker = compassTargetMarker(relative, COMPASS_HALF_SPAN)
        val markerFraction = (marker.offsetDegrees + COMPASS_HALF_SPAN).toFloat() / (COMPASS_HALF_SPAN * 2f)
        val markerWidth = 76.dp
        val markerX = (maxWidth - markerWidth) * markerFraction
        Column(
            modifier = Modifier.offset(x = markerX, y = 2.dp).width(markerWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                when (marker.turnDirection) {
                    -1 -> "← ${direction.distanceMeters} m"
                    1 -> "${direction.distanceMeters} m →"
                    else -> "${direction.distanceMeters} m"
                },
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Canvas(Modifier.size(18.dp)) {
                if (marker.turnDirection == 0) {
                    val c = center
                    val r = size.minDimension * 0.32f
                    drawCircle(Gold.copy(alpha = 0.2f), r * 1.65f)
                    drawCircle(Gold, r, style = Stroke(3f))
                    drawLine(Gold, Offset(c.x, c.y + r), Offset(c.x, size.height), 3f)
                } else {
                    val pointsLeft = marker.turnDirection < 0
                    val tipX = if (pointsLeft) size.width * 0.15f else size.width * 0.85f
                    val tailX = if (pointsLeft) size.width * 0.78f else size.width * 0.22f
                    val chevron = Path().apply {
                        moveTo(tailX, size.height * 0.16f)
                        lineTo(tipX, size.height * 0.5f)
                        lineTo(tailX, size.height * 0.84f)
                    }
                    drawPath(chevron, Gold.copy(alpha = 0.26f), style = Stroke(8f, cap = StrokeCap.Round))
                    drawPath(chevron, Gold, style = Stroke(3f, cap = StrokeCap.Round))
                }
            }
        }

        Text(
            text = "${direction.heading}  ${normalizeDegrees(direction.degrees)}°",
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = direction.destination.uppercase(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 4.dp).width(180.dp),
            color = Gold,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
        Text(
            text = if (direction.liveHeading) "LIVE SENSOR" else "DEMO HEADING",
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 4.dp),
            color = if (direction.liveHeading) Mint else Muted,
            fontSize = 9.sp,
            letterSpacing = 1.1.sp,
        )
    }
}

@Composable
private fun MiniMap(direction: DirectionHud, modifier: Modifier = Modifier) {
    var closeRange by rememberSaveable { mutableStateOf(false) }
    val rangeMeters = if (closeRange) 100 else 250
    val relative = relativeBearingDegrees(direction.degrees, direction.targetBearingDegrees)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0x94101D19))
            .border(2.dp, Color.White.copy(alpha = 0.34f), CircleShape)
            .clickable { closeRange = !closeRange },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val radius = size.minDimension / 2f
            drawCircle(Color.Black.copy(alpha = 0.16f), radius)
            drawCircle(Muted.copy(alpha = 0.22f), radius * 0.66f, style = Stroke(1.5f))
            drawCircle(Muted.copy(alpha = 0.15f), radius * 0.34f, style = Stroke(1.2f))
            drawLine(Muted.copy(alpha = 0.2f), Offset(center.x, 0f), Offset(center.x, size.height), 1f)
            drawLine(Muted.copy(alpha = 0.2f), Offset(0f, center.y), Offset(size.width, center.y), 1f)

            val route = Path().apply {
                moveTo(center.x, center.y + radius * 0.46f)
                cubicTo(
                    center.x - radius * 0.12f,
                    center.y + radius * 0.18f,
                    center.x + radius * 0.22f,
                    center.y - radius * 0.02f,
                    center.x + radius * 0.08f,
                    center.y - radius * 0.36f,
                )
            }
            drawPath(route, Mint.copy(alpha = 0.55f), style = Stroke(4f, cap = StrokeCap.Round))

            val angle = Math.toRadians((relative - 90).toDouble())
            val distanceRatio = (direction.distanceMeters.toFloat() / rangeMeters).coerceIn(0.24f, 0.88f)
            val marker = Offset(
                center.x + kotlin.math.cos(angle).toFloat() * radius * distanceRatio,
                center.y + kotlin.math.sin(angle).toFloat() * radius * distanceRatio,
            )
            drawCircle(Gold.copy(alpha = 0.22f), 13f, marker)
            drawCircle(Gold, 7f, marker)
            drawCircle(Color.White, 3f, marker)

            val player = Path().apply {
                moveTo(center.x, center.y - 13f)
                lineTo(center.x - 9f, center.y + 10f)
                lineTo(center.x, center.y + 5f)
                lineTo(center.x + 9f, center.y + 10f)
                close()
            }
            drawPath(player, Mint)
        }
        Text(
            "N",
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "${rangeMeters}m",
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
            color = Muted,
            fontSize = 8.sp,
        )
    }
}

private enum class DrawerSide { LEFT, RIGHT }

@Composable
private fun QuestDrawer(
    title: String,
    quests: List<Quest>,
    onComplete: (QuestIdentity) -> Unit,
    onNavigate: (Quest) -> Unit,
    activeNavigationQuestIdentity: QuestIdentity?,
    side: DrawerSide,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
) {
    var dragDistance by remember { mutableFloatStateOf(0f) }
    val questScrollState = rememberScrollState()
    val panelColor = if (expanded) Panel else Color(0x73162A24)
    val innerAlignment = if (side == DrawerSide.LEFT) Alignment.CenterEnd else Alignment.CenterStart
    Column(
        modifier = modifier
            .background(panelColor, RoundedCornerShape(18.dp))
            .border(1.dp, Color.White.copy(alpha = if (expanded) 0.14f else 0.08f), RoundedCornerShape(18.dp))
            .testTag("quest_drawer_${title.lowercase()}")
            .pointerInput(side, expanded) {
                detectHorizontalDragGestures(
                    onDragStart = { dragDistance = 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragDistance += amount
                    },
                    onDragEnd = {
                        onExpandedChange(
                            drawerExpandedAfterDrag(
                                isLeftDrawer = side == DrawerSide.LEFT,
                                isExpanded = expanded,
                                dragDistance = dragDistance,
                            ),
                        )
                    },
                )
            }
            .padding(if (expanded) 20.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (expanded) 13.dp else 9.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Column {
                Text(title, color = Mint, fontSize = 11.sp, letterSpacing = 2.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (expanded) "ACTIVE QUESTS" else "${quests.size} ACTIVE",
                    color = Color.White,
                    fontSize = if (expanded) 20.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                modifier = Modifier
                    .align(innerAlignment)
                    .width(48.dp)
                    .height(48.dp)
                    .semantics {
                        val panelName = if (side == DrawerSide.LEFT) "Today" else "Next"
                        val action = if (expanded) "축소" else "확장"
                        contentDescription = "$panelName Quest 패널 $action"
                    }
                    .clickable { onExpandedChange(!expanded) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(5.dp)
                        .height(44.dp)
                        .background(Mint.copy(alpha = 0.72f), RoundedCornerShape(4.dp)),
                )
            }
        }
        if (expanded) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(questScrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (quests.isEmpty()) {
                    Text(
                        "All clear",
                        color = Muted,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 20.dp),
                    )
                } else {
                    quests.forEach { quest ->
                        QuestCard(
                            quest = quest,
                            isNavigating = quest.identity == activeNavigationQuestIdentity,
                            onComplete = onComplete,
                            onNavigate = onNavigate,
                        )
                    }
                }
                if (questScrollState.maxValue > 0) {
                    Text(
                        "END OF ${title.uppercase()}",
                        color = Muted,
                        fontSize = 9.sp,
                        letterSpacing = 1.1.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp),
                    )
                }
                footer?.let {
                    Spacer(Modifier.height(4.dp))
                    it()
                }
            }
        } else if (quests.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("All clear", color = Muted)
            }
        } else {
            quests.take(3).forEach { quest ->
                CompactQuestRow(quest, isNavigating = quest.identity == activeNavigationQuestIdentity)
            }
            if (quests.size > 3) {
                Text(
                    "+${quests.size - 3} MORE",
                    color = Gold.copy(alpha = 0.85f),
                    fontSize = 9.sp,
                    letterSpacing = 1.1.sp,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "DRAG INWARD",
                color = Muted,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                modifier = Modifier.align(if (side == DrawerSide.LEFT) Alignment.End else Alignment.Start),
            )
        }
    }
}

@Composable
private fun CompactQuestRow(quest: Quest, isNavigating: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (quest.hierarchyDepth > 0) {
            Spacer(Modifier.width((quest.hierarchyDepth.coerceAtMost(3) * 8).dp))
            Text("↳", color = Muted, fontSize = 10.sp)
        }
        Box(
            Modifier
                .size(if (isNavigating) 9.dp else 6.dp)
                .background(if (isNavigating) Gold else sourceColor(quest.source), CircleShape),
        )
        Text(quest.title, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (quest.directSubtaskCount > 0) {
            Text("${quest.directSubtaskCount} SUB", color = Gold.copy(alpha = 0.85f), fontSize = 8.sp, maxLines = 1)
        }
        if (!quest.userCreated) Text(quest.timeLabel, color = Muted, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun IntegrationControls(
    state: QuestHudState,
    onConnectGoogle: () -> Unit,
    onEnableLocation: () -> Unit,
    onCancelNavigation: () -> Unit,
    onOpenReader: () -> Unit,
    onOpenConversation: () -> Unit,
    taskListFilterLabel: String,
    showTaskListFilter: Boolean,
    onCycleTaskListFilter: () -> Unit,
    skinMessage: String,
    hasCustomSkin: Boolean,
    onChooseSkin: () -> Unit,
    onResetSkin: () -> Unit,
    localStorageMessage: String?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        localStorageMessage?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 11.sp) }
        SyncLine(state.syncStatus, state.syncMessage)
        OutlinedButton(
            onClick = onOpenReader,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("READER · 기존 기능", color = Gold, fontSize = 10.sp)
        }
        OutlinedButton(
            onClick = onOpenConversation,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("원문에서 할 일 만들기", color = Mint, fontSize = 12.sp)
        }
        if (showTaskListFilter) {
            OutlinedButton(
                onClick = onCycleTaskListFilter,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "TASK LIST · $taskListFilterLabel",
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            state.navigationMessage,
            color = if (state.navigationStatus == NavigationStatus.LIVE) Mint else Muted,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = onEnableLocation,
            enabled = state.navigationStatus !in setOf(
                NavigationStatus.RESOLVING_TARGET,
                NavigationStatus.REQUESTING_PERMISSION,
                NavigationStatus.WAITING_FOR_FIX,
                NavigationStatus.LIVE,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when (state.navigationStatus) {
                    NavigationStatus.RESOLVING_TARGET -> "RESOLVING TARGET"
                    NavigationStatus.REQUESTING_PERMISSION -> "LOCATION PERMISSION"
                    NavigationStatus.WAITING_FOR_FIX -> "WAITING FOR LOCATION"
                    NavigationStatus.LIVE -> "LOCATION LIVE"
                    NavigationStatus.DENIED -> "RETRY LOCATION"
                    else -> "ENABLE LOCATION"
                },
                fontSize = 11.sp,
            )
        }
        if (state.activeNavigationQuestIdentity != null) {
            OutlinedButton(
                onClick = onCancelNavigation,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("STOP NAVIGATION", color = Gold, fontSize = 11.sp)
            }
        }
        Button(
            onClick = onConnectGoogle,
            enabled = state.syncStatus != SyncStatus.CONNECTING,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
        ) {
            Text(
                when (state.syncStatus) {
                    SyncStatus.CONNECTED,
                    SyncStatus.PARTIAL,
                    -> "SYNC AGAIN"
                    SyncStatus.CONNECTING -> "SYNCING..."
                    SyncStatus.ERROR -> "RECONNECT GOOGLE"
                    SyncStatus.DEMO -> "CONNECT GOOGLE"
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onChooseSkin, modifier = Modifier.weight(1f)) {
                Text("PNG SKIN", fontSize = 11.sp)
            }
            if (hasCustomSkin) {
                OutlinedButton(onClick = onResetSkin) { Text("RESET", fontSize = 11.sp) }
            }
        }
        Text(skinMessage, color = Muted, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun QuestCard(
    quest: Quest,
    isNavigating: Boolean,
    onComplete: (QuestIdentity) -> Unit,
    onNavigate: (Quest) -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(start = (quest.hierarchyDepth.coerceAtMost(4) * 12).dp)
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.055f), RoundedCornerShape(18.dp))
            .border(
                width = if (isNavigating) 1.dp else 0.dp,
                color = if (isNavigating) Gold.copy(alpha = 0.75f) else Color.Transparent,
                shape = RoundedCornerShape(18.dp),
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(30.dp).border(2.dp, sourceColor(quest.source), CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(8.dp).background(sourceColor(quest.source), CircleShape))
        }
        Column(Modifier.weight(1f)) {
            if (quest.hierarchyDepth > 0) {
                Text(
                    "↳ SUBTASK · LEVEL ${quest.hierarchyDepth}",
                    color = Gold.copy(alpha = 0.82f),
                    fontSize = 9.sp,
                    letterSpacing = 0.8.sp,
                )
            } else if (quest.directSubtaskCount > 0) {
                Text(
                    "${quest.directSubtaskCount} SUBTASK${if (quest.directSubtaskCount == 1) "" else "S"}",
                    color = Gold.copy(alpha = 0.82f),
                    fontSize = 9.sp,
                    letterSpacing = 0.8.sp,
                )
            }
            Text(quest.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "${quest.timeLabel} · ${questSourceLabel(quest)}",
                color = Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            quest.locationLabel?.let { location ->
                Text(
                    location,
                    color = Gold.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (quest.completionPending) {
                Text(
                    "TASKS에 완료 상태를 반영하는 중입니다…",
                    color = Gold,
                    fontSize = 10.sp,
                )
            } else if (quest.completionError != null) {
                Text(
                    "완료 동기화에 실패했습니다. 다시 시도할 수 있습니다.",
                    color = Color(0xFFFF8A80),
                    fontSize = 10.sp,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (quest.locationLabel != null) {
                    TextButton(onClick = { onNavigate(quest) }, enabled = !isNavigating) {
                        Text(if (isNavigating) "TRACKING" else "NAVIGATE", color = Gold, fontSize = 10.sp)
                    }
                }
                if (quest.source != QuestSource.CALENDAR) TextButton(
                    onClick = { onComplete(quest.identity) },
                    enabled = !quest.completionPending,
                    modifier = Modifier.testTag("quest_complete_${quest.id}"),
                ) {
                    Text(
                        when {
                            quest.completionPending -> "SYNCING…"
                            quest.completionError != null -> "RETRY COMPLETE"
                            else -> "COMPLETE"
                        },
                        color = if (quest.completionPending) Muted else Mint,
                        fontSize = 10.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncLine(status: SyncStatus, message: String) {
    val color = when (status) {
        SyncStatus.CONNECTED -> Mint
        SyncStatus.PARTIAL -> Gold
        SyncStatus.ERROR -> Color(0xFFFF8A80)
        SyncStatus.CONNECTING -> Gold
        SyncStatus.DEMO -> Muted
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(message, color = color, fontSize = 12.sp, maxLines = 2)
    }
}

@Composable
private fun RewardOverlay(quest: Quest?, onConsumed: () -> Unit) {
    AnimatedVisibility(visible = quest != null, enter = fadeIn(), exit = fadeOut()) {
        LaunchedEffect(quest?.id) {
            if (quest != null) {
                delay(1_100)
                onConsumed()
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(20.dp)) {
            val footer = if (maxHeight < 500.dp || maxWidth < 390.dp) 96.dp else 152.dp
            val noticeWidth = minOf(260.dp, maxWidth * 0.45f)
            Box(Modifier.fillMaxSize().padding(bottom = footer), contentAlignment = Alignment.BottomStart) {
                Column(Modifier.width(noticeWidth).background(Panel, RoundedCornerShape(12.dp)).padding(12.dp)) {
                    Text("QUEST COMPLETE", color = Gold, fontSize = 12.sp)
                    Text(quest?.title.orEmpty(), color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun sourceColor(source: QuestSource): Color = when (source) {
    QuestSource.LOCAL -> Gold
    QuestSource.CALENDAR -> Color(0xFF8AB4F8)
    QuestSource.TASKS -> Mint
}

private fun taskListFilterLabel(
    options: List<TaskListFilterOption>,
    selectedTaskListId: String?,
): String = options.firstOrNull { it.id == selectedTaskListId }?.title ?: "ALL"

private fun questSourceLabel(quest: Quest): String = if (
    quest.source == QuestSource.TASKS && !quest.remoteListTitle.isNullOrBlank()
) {
    "TASKS · ${quest.remoteListTitle}"
} else {
    if (quest.source == QuestSource.LOCAL) {
        if (quest.userCreated) "LOCAL · 내 Quest" else "SAMPLE · 예제"
    } else quest.source.name
}
