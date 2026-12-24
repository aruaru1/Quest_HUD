package com.aruaru.questhud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import com.aruaru.questhud.conversation.ConversationSession
import android.widget.Toast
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
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialPanel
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
import com.aruaru.questhud.model.TaskLoadStatus
import com.aruaru.questhud.model.filterQuestsByTaskList
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.model.nextTaskListFilter
import com.aruaru.questhud.reader.ReaderClip
import com.aruaru.questhud.reader.ReaderStore
import com.aruaru.questhud.reader.ReaderTouchSurface
import com.aruaru.questhud.reader.SpatialReader
import com.aruaru.questhud.reader.TransparentSpatialReader
import com.aruaru.questhud.reader.next
import com.aruaru.questhud.skin.CompassSkinBitmapLoadResult
import com.aruaru.questhud.skin.CompassSkinBitmapLoader
import com.aruaru.questhud.skin.CompassSkinBitmapRequest
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.key
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import com.aruaru.questhud.BuildConfig
import com.aruaru.questhud.R
import com.aruaru.questhud.data.LOCAL_QUEST_LABEL
import com.aruaru.questhud.data.demoQuestTitleRes
import com.aruaru.questhud.data.demoTaskListTitleRes
import com.aruaru.questhud.model.DirectionHudDefaults
import com.aruaru.questhud.model.QuestTimeLabel
import com.aruaru.questhud.reader.ReaderMode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import com.aruaru.questhud.model.hudQuestSplit
import com.aruaru.questhud.model.minutesUntilNextEvent
import com.aruaru.questhud.model.nextScheduledEvent
import java.time.format.DateTimeFormatter
import java.io.File
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import com.aruaru.questhud.navigation.HeadingRouter
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

private val Ink = Color(0xFF071310)
private val Panel = Color(0xE6162A24)
private val Ribbon = Color(0x180A1512)
private val Mint = Color(0xFF70F7C2)
private val Gold = Color(0xFFFFD166)
private val Muted = Color(0xFFB8D0C7)
private val Danger = Color(0xFFFF8A80)
private const val COMPASS_HALF_SPAN = 60
/** Layout size (dp, before HUD scale) of the single spatial HUD panel. */
private val SPATIAL_HUD_WIDTH = SpatialHudGeometry.PANEL_WIDTH_DP.dp
private val SPATIAL_HUD_HEIGHT = SpatialHudGeometry.PANEL_HEIGHT_DP.dp

// In space the corner elements move inward, where the glasses are sharper.
private val SPACE_GEAR_TOP = 13.dp // Centered on the compass ribbon, right beside it.
private val SPACE_GEAR_END = 152.dp
private val SPACE_SIDE_INSET = 48.dp
private val SPACE_BOTTOM_INSET = 64.dp
// Room for the larger text.
private val SPACE_PANEL_WIDTH = 256.dp
private val SPACE_PANEL_HEIGHT = 344.dp
private const val SPACE_FONT_SCALE = 1.15f
/** Fixed size of the settings panel; it does not follow the HUD scale. */
private val SETTINGS_PANEL_WIDTH = 380.dp
private val SETTINGS_PANEL_HEIGHT = 560.dp
/** Stand-in direction inside the main HUD state; the live value travels separately. */
private val DETACHED_DIRECTION = DirectionHud()
private val compassSkinBitmapLoader = CompassSkinBitmapLoader()
private const val MILLIS_PER_MINUTE = 60_000L
private const val REWARD_NOTICE_MS = 1_100L
/** Long enough to notice a wrong checkbox and point at the undo button on glasses. */
private const val UNDO_NOTICE_MS = 5_000L

/** The user's own device-local tasks; samples and Google items are changed elsewhere. */
private val Quest.isEditable: Boolean
    get() = userCreated && source == QuestSource.LOCAL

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
    headingRouter: HeadingRouter? = null,
) {
    // Heading changes up to ~30 times a second. Keep it out of the main HUD state so only the
    // compass and mini map recompose, not every panel.
    // derivedStateOf only notifies readers when its result actually changes.
    val fullState = stateFlow.collectAsState()
    val state by remember(fullState) { derivedStateOf { fullState.value.copy(direction = DETACHED_DIRECTION) } }
    val direction = remember(fullState) { derivedStateOf { fullState.value.direction } }
    val localState by sourceWorkspace.state.collectAsState()
    val localStorageMessage = if (localState.storageError || (localState.storageBlocked && !localState.busy))
        stringResource(R.string.hud_local_storage_error) else null
    val experienceState by experienceCoordinator.state.collectAsState()
    val readerStore = remember(experienceState.readerClip?.id) { ReaderStore() }
    val modeStateHolder = rememberSaveableStateHolder()
    val appContext = LocalContext.current.applicationContext
    val hudPreferences = remember(appContext) { HudPreferences(appContext) }
    val hudSettings by hudPreferences.settings.collectAsState()
    // On an XR device (session present) head tracking, the follow mode and north alignment
    // apply in both spaces: Home Space shows the flat HUD as a window, Full Space the panel.
    val xrSession = LocalSession.current
    val xrDevice = remember(appContext) {
        listOf("android.software.xr.immersive", "android.software.xr.api.spatial")
            .any(appContext.packageManager::hasSystemFeature)
    }
    val tracking = rememberHeadTracking()
    HeadYawEffect(
        tracking = tracking,
        holdWhileTurning = hudSettings.holdCompassWhileTurning,
        onHeadYaw = { yaw -> headingRouter?.onHeadYaw(yaw) },
        onHeadUnavailable = { headingRouter?.onHeadUnavailable() },
    )
    XrSpaceModeEffect(xrSession, hudSettings.followMode)
    val xrControls = if (xrSession != null) {
        XrHudControls(tracking, onRecalibrateNorth = { headingRouter?.recalibrate() })
    } else {
        null
    }
    // Hoisted above the flat/spatial switch so the settings menu (and the north prompt) stay
    // open across a Home Space <-> Full Space switch caused by changing the follow mode.
    val overlays = HudOverlays(
        menuOpen = rememberSaveable { mutableStateOf(false) },
        recalibratePromptOpen = rememberSaveable { mutableStateOf(false) },
        addTaskOpen = rememberSaveable { mutableStateOf(false) },
        editTaskId = rememberSaveable { mutableStateOf<String?>(null) },
    )
    val taskActions = remember(sourceWorkspace) {
        LocalTaskActions(
            add = sourceWorkspace::quickAdd,
            undoComplete = sourceWorkspace::undoCompleteLocal,
            edit = sourceWorkspace::editLocal,
            delete = sourceWorkspace::deleteLocal,
            isLinkedToReview = sourceWorkspace::isLinkedToReview,
        )
    }
    androidx.compose.material3.MaterialTheme {
        val spatialContentEnabled = LocalSpatialCapabilities.current.isContent3dEnabled
        val effectiveScaleTenths = effectiveHudScaleTenths(hudSettings, inFullSpace = spatialContentEnabled)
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
                    liveSpeechEnabled = liveSpeechAllowed(xrSession != null, xrDevice, spatialContentEnabled),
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
                        taskActions,
                        compassSkinPath,
                        compassSkinRevision,
                        compassSkinMessage,
                        onChooseCompassSkin,
                        onResetCompassSkin,
                        localStorageMessage,
                        hudSettings,
                        hudPreferences::update,
                        direction,
                        xrControls,
                        overlays,
                        effectiveScaleTenths,
                        onRewardConsumed,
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
                        taskActions,
                        compassSkinPath,
                        compassSkinRevision,
                        compassSkinMessage,
                        onChooseCompassSkin,
                        onResetCompassSkin,
                        localStorageMessage,
                        hudSettings,
                        hudPreferences::update,
                        direction,
                        overlays,
                        effectiveScaleTenths,
                        onRewardConsumed,
                        xr = xrControls,
                    )
                }
            }
        }
    }
}

/**
 * The spatial HUD is the flat HUD layout drawn into ONE transparent [SpatialPanel]. A single
 * panel keeps every HUD element in one plane and one surface, so the device's display lock
 * (or App follow) moves it as a unit, and the compositor has a single layer to reproject.
 */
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
    taskActions: LocalTaskActions,
    compassSkinPath: String?,
    compassSkinRevision: Long,
    compassSkinMessage: String,
    onChooseCompassSkin: () -> Unit,
    onResetCompassSkin: () -> Unit,
    localStorageMessage: String?,
    hudSettings: HudSettings,
    onUpdateHudSettings: ((HudSettings) -> HudSettings) -> Unit,
    direction: State<DirectionHud>,
    controls: XrHudControls?,
    overlays: HudOverlays,
    effectiveScaleTenths: Int,
    onRewardConsumed: () -> Unit,
) {
    val scale = effectiveScaleTenths / 10f * SpatialHudGeometry.BASE_SCALE
    HudSubspace(hudSettings.followMode, controls?.tracking) {
        SpatialPanel(SubspaceModifier.width(SPATIAL_HUD_WIDTH * scale).height(SPATIAL_HUD_HEIGHT * scale)) {
            FlatQuestHud(
                state,
                onComplete,
                onNavigate,
                onCancelNavigation,
                onConnectGoogle,
                onEnableLocation,
                onOpenReader,
                onOpenConversation,
                taskActions,
                compassSkinPath,
                compassSkinRevision,
                compassSkinMessage,
                onChooseCompassSkin,
                onResetCompassSkin,
                localStorageMessage,
                hudSettings,
                onUpdateHudSettings,
                direction,
                overlays,
                effectiveScaleTenths,
                onRewardConsumed,
                xr = controls,
                inSpace = true,
            )
        }
    }
}

/** Head tracking state and actions that only an XR device's HUD settings show. */
private class XrHudControls(
    val tracking: HeadTrackingController,
    val onRecalibrateNorth: () -> Unit,
)

/** Overlay visibility that must survive the flat <-> spatial HUD switch. */
private class HudOverlays(
    val menuOpen: MutableState<Boolean>,
    val recalibratePromptOpen: MutableState<Boolean>,
    val addTaskOpen: MutableState<Boolean>,
    val editTaskId: MutableState<String?>,
)

/** Changes to the user's own device-local tasks. Every callback gets null once it is on disk. */
private class LocalTaskActions(
    val add: (String, (UiText?) -> Unit) -> Unit,
    val undoComplete: (QuestIdentity, (UiText?) -> Unit) -> Unit,
    val edit: (QuestIdentity, String, (UiText?) -> Unit) -> Unit,
    val delete: (QuestIdentity, (UiText?) -> Unit) -> Unit,
    val isLinkedToReview: (QuestIdentity) -> Boolean,
)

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
    taskActions: LocalTaskActions,
    compassSkinPath: String?,
    compassSkinRevision: Long,
    compassSkinMessage: String,
    onChooseCompassSkin: () -> Unit,
    onResetCompassSkin: () -> Unit,
    localStorageMessage: String?,
    hudSettings: HudSettings,
    onUpdateHudSettings: ((HudSettings) -> HudSettings) -> Unit,
    direction: State<DirectionHud>,
    overlays: HudOverlays,
    effectiveScaleTenths: Int,
    onRewardConsumed: () -> Unit,
    xr: XrHudControls? = null,
    inSpace: Boolean = false,
) {
    val taskListOptions = state.taskLists
    var selectedTaskListId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(taskListOptions.map { it.id }) {
        if (selectedTaskListId != null && taskListOptions.none { it.id == selectedTaskListId }) {
            selectedTaskListId = null
        }
    }
    // Keep the minute clock alive even when the schedule panel is hidden. Only that
    // panel reads each tick. Grouping depends on the current local day and its zone.
    val clock = produceState(ZonedDateTime.now()) {
        while (true) {
            delay(MILLIS_PER_MINUTE - System.currentTimeMillis() % MILLIS_PER_MINUTE)
            value = ZonedDateTime.now()
        }
    }
    val today by remember(clock) {
        derivedStateOf(structuralEqualityPolicy()) { clock.value.toLocalDate().atStartOfDay(clock.value.zone) }
    }
    val split = remember(state.quests, selectedTaskListId, today) {
        hudQuestSplit(filterQuestsByTaskList(state.quests, selectedTaskListId), today)
    }
    var railExpanded by rememberSaveable { mutableStateOf(false) }
    var menuOpen by overlays.menuOpen
    var recalibratePromptOpen by overlays.recalibratePromptOpen
    var addTaskOpen by overlays.addTaskOpen
    var editTaskId by overlays.editTaskId
    val context = LocalContext.current
    val resetDoneMessage = stringResource(R.string.hud_reset_view_done)
    val resetView = {
        onUpdateHudSettings(::resetHudView)
        Toast.makeText(context, resetDoneMessage, Toast.LENGTH_SHORT).show()
    }
    // The settings panel and the north prompt are drawn OUTSIDE the scaled HUD: they keep one
    // comfortable size at every HUD scale and open centered, which is where the user looks
    // (App follow centers the panel on the view; the window/panel otherwise opens in front).
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val overlayMaxWidth = maxWidth
        val overlayMaxHeight = maxHeight
        // Scaling the density keeps the responsive breakpoints below meaningful at every HUD size.
        HudScaled(
            scale = effectiveScaleTenths / 10f * if (inSpace) SpatialHudGeometry.BASE_SCALE else 1f,
            readable = inSpace,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        // On XR glasses (panel or Home Space window) the background stays see-through;
                        // only the HUD elements are drawn. Black reads as clear on additive displays.
                        if (xr == null) Modifier.background(Brush.radialGradient(listOf(Color(0xFF18362D), Ink)))
                        else Modifier,
                    )
                    .padding(18.dp),
            ) {
                val compactLayout = maxWidth < 720.dp
                val collapsedWidth = minOf(if (inSpace) SPACE_PANEL_WIDTH else 214.dp, (maxWidth - 12.dp) / 2)
                val expandedWidth = minOf(350.dp, maxWidth)
                val footerHeight = if (maxHeight < 500.dp || maxWidth < 390.dp) 96.dp else 152.dp
                val sideInset = if (inSpace) SPACE_SIDE_INSET else 0.dp
                val bottomInset = if (inSpace) SPACE_BOTTOM_INSET else 0.dp
                val availablePanelHeight = (maxHeight - 84.dp - footerHeight - bottomInset).coerceAtLeast(96.dp)
                val collapsedHeight = minOf(if (inSpace) SPACE_PANEL_HEIGHT else 300.dp, availablePanelHeight)
                val expandedHeight = minOf(500.dp, availablePanelHeight)
                val menuButtonSize = 52.dp
                val railTargetWidth = if (railExpanded) expandedWidth else collapsedWidth
                val animatedRailWidth by animateDpAsState(railTargetWidth, label = "quest rail width")
                // In space, skip the per-frame width animation: it would redraw the whole HUD panel.
                val railWidth = if (!inSpace) animatedRailWidth else railTargetWidth
                val railAlignment = if (hudSettings.railSide == HudSide.LEFT) Alignment.TopStart else Alignment.TopEnd
                val sideAlignment = if (hudSettings.railSide == HudSide.LEFT) Alignment.TopEnd else Alignment.TopStart
                CompassRibbon(
                    direction,
                    compassSkinPath,
                    compassSkinRevision,
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = menuButtonSize + 8.dp)
                        .fillMaxWidth(if (compactLayout) 1f else 0.72f)
                        .height(78.dp),
                    onLongPress = xr?.let { { recalibratePromptOpen = true } },
                )
                HudMenuButton(
                    open = menuOpen,
                    alert = localStorageMessage != null,
                    onToggle = { menuOpen = !menuOpen },
                    onLongPress = resetView,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .then(if (inSpace) Modifier.padding(top = SPACE_GEAR_TOP, end = SPACE_GEAR_END) else Modifier)
                        .size(menuButtonSize),
                )
                HudVersionTag(
                    Modifier.align(Alignment.TopEnd).padding(
                        top = menuButtonSize + if (inSpace) SPACE_GEAR_TOP + 2.dp else 4.dp,
                        end = if (inSpace) SPACE_BOTTOM_INSET else 0.dp,
                    ),
                )
                // On narrow screens the settings panel covers the rail.
                if (!compactLayout || !menuOpen) QuestRail(
                    today = split.railToday,
                    next = split.railNext,
                    taskStatus = state.taskStatusForList(selectedTaskListId),
                    onComplete = onComplete,
                    onNavigate = onNavigate,
                    onEdit = { quest ->
                        menuOpen = false
                        addTaskOpen = false
                        editTaskId = quest.id
                    },
                    activeNavigationQuestIdentity = state.activeNavigationQuestIdentity,
                    side = hudSettings.railSide,
                    expanded = railExpanded,
                    onExpandedChange = { railExpanded = it },
                    modifier = Modifier
                        .align(railAlignment)
                        .padding(top = 84.dp, start = sideInset, end = sideInset)
                        .width(railWidth)
                        .height(if (railExpanded) expandedHeight else collapsedHeight),
                )
                if (!menuOpen && (!compactLayout || !railExpanded)) {
                    SchedulePanel(
                        clockState = clock,
                        events = split.scheduleToday,
                        upcomingCount = split.upcomingCalendarCount,
                        activeNavigationQuestIdentity = state.activeNavigationQuestIdentity,
                        onNavigate = onNavigate,
                        modifier = Modifier
                            .align(sideAlignment)
                            .padding(top = 84.dp, start = sideInset, end = sideInset)
                            .width(collapsedWidth)
                            .height(collapsedHeight),
                    )
                }
                val miniMapLeft = hudSettings.minimapCorner == HudSide.LEFT
                MiniMap(
                    directionState = direction,
                    modifier = Modifier
                        .align(if (miniMapLeft) Alignment.BottomStart else Alignment.BottomEnd)
                        .padding(start = bottomInset, end = bottomInset, bottom = bottomInset)
                        .size(if (footerHeight == 96.dp) 80.dp else 136.dp),
                )
                HudActions(
                    localStorageMessage = localStorageMessage,
                    onAddTask = {
                        menuOpen = false
                        editTaskId = null
                        addTaskOpen = true
                    },
                    onOpenConversation = onOpenConversation,
                    onOpenReader = onOpenReader,
                    modifier = Modifier.align(if (miniMapLeft) Alignment.BottomEnd else Alignment.BottomStart)
                        .padding(start = bottomInset, end = bottomInset, bottom = bottomInset)
                        .width(minOf(330.dp, (maxWidth - 88.dp).coerceAtLeast(120.dp))),
                )
                // Drawn inside the HUD because Full Space hides everything outside the HUD panel, and
                // on the side without the rail so the next checkbox stays reachable.
                CompletionNotice(
                    quest = state.rewardQuest,
                    onConsumed = onRewardConsumed,
                    onUndo = taskActions.undoComplete,
                    modifier = Modifier
                        .align(if (hudSettings.railSide == HudSide.LEFT) Alignment.BottomEnd else Alignment.BottomStart)
                        .padding(start = sideInset, end = sideInset, bottom = footerHeight + bottomInset)
                        .width(minOf(260.dp, (maxWidth - 12.dp) / 2)),
                )
            }
        }
        if (menuOpen) {
            HudSettingsPanel(
                settings = hudSettings,
                effectiveScaleTenths = effectiveScaleTenths,
                onUpdate = onUpdateHudSettings,
                xr = xr,
                onClose = { menuOpen = false },
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(minOf(SETTINGS_PANEL_WIDTH, overlayMaxWidth - 24.dp))
                    .height(minOf(SETTINGS_PANEL_HEIGHT, overlayMaxHeight - 24.dp)),
            ) {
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
            }
        }
        if (addTaskOpen) {
            AddTaskPanel(
                onAdd = taskActions.add,
                onDismiss = { addTaskOpen = false },
                // Near the top so an on-screen keyboard leaves the field and buttons visible.
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = minOf(108.dp, overlayMaxHeight / 8))
                    .width(minOf(SETTINGS_PANEL_WIDTH, overlayMaxWidth - 24.dp)),
            )
        }
        editTaskId?.let { id ->
            val quest = state.quests.firstOrNull { it.id == id && it.isEditable }
            if (quest == null) {
                LaunchedEffect(id) { editTaskId = null }
            } else {
                key(id) {
                    EditTaskPanel(
                        quest = quest,
                        linked = taskActions.isLinkedToReview(quest.identity),
                        onSave = { title, onResult -> taskActions.edit(quest.identity, title, onResult) },
                        onDelete = { onResult -> taskActions.delete(quest.identity, onResult) },
                        onDismiss = { editTaskId = null },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = minOf(108.dp, overlayMaxHeight / 8))
                            .width(minOf(SETTINGS_PANEL_WIDTH, overlayMaxWidth - 24.dp)),
                    )
                }
            }
        }
        if (recalibratePromptOpen && xr != null) {
            RecalibrateNorthPrompt(
                headTracked = direction.value.headTracked,
                onConfirm = {
                    recalibratePromptOpen = false
                    xr.onRecalibrateNorth()
                },
                onDismiss = { recalibratePromptOpen = false },
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(minOf(320.dp, overlayMaxWidth - 24.dp)),
            )
        }
    }
}

/**
 * Renders 2D content at [scale]× its normal size while keeping its dp layout unchanged. [readable]
 * makes text larger and bolder: thin strokes shimmer when the HUD moves with the head.
 */
@Composable
private fun HudScaled(scale: Float, readable: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val textStyle = LocalTextStyle.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * scale, density.fontScale * if (readable) SPACE_FONT_SCALE else 1f),
        LocalTextStyle provides if (readable) textStyle.copy(fontWeight = FontWeight.SemiBold) else textStyle,
        content = content,
    )
}

/** Product name and version, e.g. "PolaPoint XR v0.2.0"; debug builds say so. */
@Composable
private fun appNameWithVersion(): String = stringResource(
    if (BuildConfig.DEBUG) R.string.app_name_with_version_debug else R.string.app_name_with_version,
    BuildConfig.VERSION_NAME,
)

/** A small, low-contrast name and version label for the HUD's top row. */
@Composable
private fun HudVersionTag(modifier: Modifier = Modifier) {
    Text(
        appNameWithVersion(),
        color = Muted.copy(alpha = 0.7f),
        fontSize = 9.sp,
        lineHeight = 12.sp,
        maxLines = 1,
        modifier = modifier.testTag("hud_app_version"),
    )
}

@Composable
private fun HudMenuButton(
    open: Boolean,
    alert: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(if (open) R.string.hud_menu_close else R.string.hud_menu_open)
    val resetLabel = stringResource(R.string.hud_reset_view_action)
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (open) Mint else Panel)
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .testTag("hud_menu_button")
            .semantics { contentDescription = description }
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = resetLabel,
                onLongClick = onLongPress,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val gearColor = if (open) Ink else Mint
        Canvas(Modifier.size(26.dp)) {
            val radius = size.minDimension / 2f
            for (tooth in 0 until 8) {
                val angle = Math.toRadians(tooth * 45.0)
                val cos = kotlin.math.cos(angle).toFloat()
                val sin = kotlin.math.sin(angle).toFloat()
                drawLine(
                    gearColor,
                    Offset(center.x + cos * radius * 0.55f, center.y + sin * radius * 0.55f),
                    Offset(center.x + cos * radius * 0.95f, center.y + sin * radius * 0.95f),
                    strokeWidth = radius * 0.32f,
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(gearColor, radius * 0.6f, style = Stroke(radius * 0.22f))
        }
        if (alert) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(9.dp)
                    .background(Color(0xFFFF8A80), CircleShape),
            )
        }
    }
}

@Composable
private fun HudSettingsPanel(
    settings: HudSettings,
    effectiveScaleTenths: Int,
    onUpdate: ((HudSettings) -> HudSettings) -> Unit,
    xr: XrHudControls?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    integrationControls: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .background(Panel, RoundedCornerShape(18.dp))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .testTag("hud_settings_panel")
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            appNameWithVersion(),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("hud_settings_app_version"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.hud_settings_title),
                color = Mint,
                fontSize = 11.sp,
                letterSpacing = 2.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.hud_settings_close), color = Color.White, fontSize = 11.sp)
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SettingLabel(stringResource(R.string.hud_scale_label))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val smaller = stringResource(R.string.hud_scale_decrease)
                val larger = stringResource(R.string.hud_scale_increase)
                OutlinedButton(
                    onClick = { onUpdate { it.copy(scaleTenths = HudScale.step(it.scaleTenths, -1)) } },
                    enabled = settings.scaleTenths > HudScale.MIN_TENTHS,
                    modifier = Modifier.testTag("hud_scale_decrease").semantics { contentDescription = smaller },
                ) { Text("−", color = Color.White, fontSize = 16.sp) }
                Text(
                    HudScale.label(settings.scaleTenths),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("hud_scale_value"),
                )
                OutlinedButton(
                    onClick = { onUpdate { it.copy(scaleTenths = HudScale.step(it.scaleTenths, 1)) } },
                    enabled = settings.scaleTenths < HudScale.MAX_TENTHS,
                    modifier = Modifier.testTag("hud_scale_increase").semantics { contentDescription = larger },
                ) { Text("+", color = Color.White, fontSize = 16.sp) }
            }
            if (effectiveScaleTenths != settings.scaleTenths) {
                Text(
                    stringResource(R.string.hud_scale_effective, HudScale.label(effectiveScaleTenths)),
                    color = Gold,
                    fontSize = 10.sp,
                    modifier = Modifier.testTag("hud_scale_effective"),
                )
            }
            Text(stringResource(R.string.hud_reset_view_tip), color = Muted, fontSize = 10.sp)
            SettingLabel(stringResource(R.string.hud_rail_side_label))
            SideChoice(
                selected = settings.railSide,
                leftLabel = stringResource(R.string.hud_side_left),
                rightLabel = stringResource(R.string.hud_side_right),
                tagPrefix = "hud_rail_side",
                onSelect = { side -> onUpdate { it.copy(railSide = side) } },
            )
            SettingLabel(stringResource(R.string.hud_minimap_corner_label))
            SideChoice(
                selected = settings.minimapCorner,
                leftLabel = stringResource(R.string.hud_corner_bottom_left),
                rightLabel = stringResource(R.string.hud_corner_bottom_right),
                tagPrefix = "hud_minimap_corner",
                onSelect = { side -> onUpdate { it.copy(minimapCorner = side) } },
            )
            xr?.let { controls ->
                XrSettings(settings, onUpdate, controls)
            }
            SettingLabel(stringResource(R.string.hud_language_label))
            LanguageChoice()
            Spacer(Modifier.height(4.dp))
            SettingLabel(stringResource(R.string.hud_settings_connections))
            integrationControls()
        }
    }
}

@Composable
private fun XrSettings(
    settings: HudSettings,
    onUpdate: ((HudSettings) -> HudSettings) -> Unit,
    controls: XrHudControls,
) {
    val trackingStatus = controls.tracking.status
    val trackingActive = trackingStatus == HeadTrackingStatus.ACTIVE
    SettingLabel(stringResource(R.string.hud_follow_mode_label))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            HudFollowMode.APP_FOLLOW to R.string.hud_follow_mode_app_follow,
            HudFollowMode.APP_FOLLOW_PREDICT to R.string.hud_follow_mode_app_follow_predict,
            HudFollowMode.APP_FOLLOW_PREDICT_MORE to R.string.hud_follow_mode_app_follow_predict_more,
            HudFollowMode.APP_FOLLOW_SMOOTH to R.string.hud_follow_mode_app_follow_smooth,
            HudFollowMode.DEVICE_LOCK to R.string.hud_follow_mode_device_lock,
        ).forEach { (mode, labelRes) ->
            val tag = "hud_follow_mode_${mode.name.lowercase()}"
            val onClick = { onUpdate { it.copy(followMode = mode) } }
            if (mode == settings.followMode) {
                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                    modifier = Modifier.fillMaxWidth().testTag(tag),
                ) { Text(stringResource(labelRes), fontSize = 11.sp, maxLines = 1) }
            } else {
                OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag)) {
                    Text(stringResource(labelRes), color = Color.White, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
    Text(
        stringResource(
            when {
                settings.followMode == HudFollowMode.DEVICE_LOCK -> R.string.hud_follow_mode_device_lock_hint
                !trackingActive -> R.string.hud_follow_mode_needs_tracking
                settings.followMode.predictionLeadMillis != null -> R.string.hud_follow_mode_app_follow_predict_hint
                settings.followMode == HudFollowMode.APP_FOLLOW_SMOOTH -> R.string.hud_follow_mode_app_follow_smooth_hint
                else -> R.string.hud_follow_mode_app_follow_hint
            },
        ),
        color = Muted,
        fontSize = 10.sp,
    )
    val holdLabel = stringResource(
        if (settings.holdCompassWhileTurning) R.string.hud_hold_compass_on else R.string.hud_hold_compass_off,
    )
    OutlinedButton(
        onClick = { onUpdate { it.copy(holdCompassWhileTurning = !it.holdCompassWhileTurning) } },
        modifier = Modifier.fillMaxWidth().testTag("hud_hold_compass"),
    ) {
        Text(holdLabel, color = if (settings.holdCompassWhileTurning) Mint else Color.White, fontSize = 11.sp, maxLines = 1)
    }
    SettingLabel(stringResource(R.string.hud_head_tracking_label))
    Text(stringResource(R.string.hud_head_tracking_rationale), color = Muted, fontSize = 10.sp)
    Text(
        stringResource(
            when (trackingStatus) {
                HeadTrackingStatus.ACTIVE -> R.string.hud_head_tracking_on
                HeadTrackingStatus.PENDING -> R.string.hud_head_tracking_pending
                HeadTrackingStatus.PERMISSION_DENIED -> R.string.hud_head_tracking_denied
                HeadTrackingStatus.UNAVAILABLE -> R.string.hud_head_tracking_unavailable
            },
        ),
        color = if (trackingActive) Mint else Muted,
        fontSize = 11.sp,
        modifier = Modifier.testTag("hud_head_tracking_status"),
    )
    if (controls.tracking.permissionPermanentlyDenied) {
        // The system will not show the permission dialog again: only app settings can grant it.
        Text(stringResource(R.string.hud_head_tracking_settings_hint), color = Muted, fontSize = 10.sp)
        OutlinedButton(
            onClick = controls.tracking.openAppSettings,
            modifier = Modifier.fillMaxWidth().testTag("hud_head_tracking_open_settings"),
        ) {
            Text(stringResource(R.string.hud_head_tracking_open_settings), color = Gold, fontSize = 11.sp)
        }
    } else if (trackingStatus == HeadTrackingStatus.PERMISSION_DENIED || trackingStatus == HeadTrackingStatus.UNAVAILABLE) {
        OutlinedButton(onClick = controls.tracking.retry, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.hud_head_tracking_retry), color = Gold, fontSize = 11.sp)
        }
    }
    if (trackingActive) {
        OutlinedButton(
            onClick = controls.onRecalibrateNorth,
            modifier = Modifier.fillMaxWidth().testTag("hud_recalibrate_north"),
        ) { Text(stringResource(R.string.hud_recalibrate_north), color = Gold, fontSize = 11.sp) }
        Text(stringResource(R.string.hud_recalibrate_north_hint), color = Muted, fontSize = 10.sp)
        Text(
            stringResource(R.string.hud_recalibrate_long_press_tip),
            color = Muted,
            fontSize = 10.sp,
            modifier = Modifier.testTag("hud_recalibrate_long_press_tip"),
        )
    }
}

/** Always-visible entry points. A storage problem replaces them with the recovery entry. */
@Composable
private fun HudActions(
    localStorageMessage: String?,
    onAddTask: () -> Unit,
    onOpenConversation: () -> Unit,
    onOpenReader: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (localStorageMessage != null) {
        Button(
            onClick = onOpenConversation,
            modifier = modifier.testTag("open_source_review"),
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
        ) { Text(localStorageMessage, fontSize = 12.sp) }
        return
    }
    val padding = PaddingValues(horizontal = 6.dp)
    val sourceDescription = stringResource(R.string.hud_create_tasks_from_source)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = onAddTask,
            modifier = Modifier.weight(1.4f).testTag("hud_add_task"),
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
            contentPadding = padding,
        ) { Text(stringResource(R.string.hud_add_task), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        OutlinedButton(
            onClick = onOpenConversation,
            modifier = Modifier.weight(1f).testTag("open_source_review")
                .semantics { contentDescription = sourceDescription },
            contentPadding = padding,
        ) { Text(stringResource(R.string.hud_source_short), color = Mint, fontSize = 13.sp, maxLines = 1) }
        OutlinedButton(
            onClick = onOpenReader,
            modifier = Modifier.weight(1f).testTag("hud_open_reader"),
            contentPadding = padding,
        ) { Text(stringResource(R.string.hud_reader_short), color = Gold, fontSize = 13.sp, maxLines = 1) }
    }
}

@Composable
private fun AddTaskPanel(
    onAdd: (String, (UiText?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) = TaskTitlePanel(
    heading = stringResource(R.string.hud_add_task),
    hint = stringResource(R.string.hud_add_task_hint),
    initialTitle = "",
    tag = "hud_add_task",
    onSave = onAdd,
    onDismiss = onDismiss,
    modifier = modifier,
)

@Composable
private fun EditTaskPanel(
    quest: Quest,
    linked: Boolean,
    onSave: (String, (UiText?) -> Unit) -> Unit,
    onDelete: ((UiText?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (linked) {
        BackHandler(onBack = onDismiss)
        TaskPanelFrame("hud_edit_task", stringResource(R.string.hud_task_edit_title), modifier) {
            Text(quest.title, color = Color.White, fontSize = 14.sp)
            Text(stringResource(R.string.hud_task_linked), color = Gold, fontSize = 13.sp, lineHeight = 19.sp)
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.source_review_cancel), color = Color.White, fontSize = 13.sp)
            }
        }
    } else {
        TaskTitlePanel(
            heading = stringResource(R.string.hud_task_edit_title),
            hint = stringResource(R.string.hud_task_edit_hint),
            initialTitle = quest.title,
            tag = "hud_edit_task",
            onSave = onSave,
            onDismiss = onDismiss,
            onDelete = onDelete,
            modifier = modifier,
        )
    }
}

@Composable
private fun TaskPanelFrame(
    tag: String,
    heading: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .background(Panel, shape)
            .border(1.dp, Mint.copy(alpha = 0.5f), shape)
            .testTag("${tag}_panel")
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(heading, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

/** One-field task editor. The typed text stays until the task is really on disk. */
@Composable
private fun TaskTitlePanel(
    heading: String,
    hint: String,
    initialTitle: String,
    tag: String,
    onSave: (String, (UiText?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (((UiText?) -> Unit) -> Unit)? = null,
) {
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<UiText?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val inputError = reviewEditError(title.trim(), ConversationSession.MAX_ACTION_TEXT_LENGTH)
    val shownError = saveError ?: inputError.takeIf { title.isNotEmpty() }
    val focusRequester = remember { FocusRequester() }
    val run = { action: ((UiText?) -> Unit) -> Unit ->
        if (!saving) {
            saving = true
            saveError = null
            action { error ->
                saving = false
                saveError = error
                confirmDelete = false
                if (error == null) onDismiss()
            }
        }
    }
    val save = { if (inputError == null) run { onSave(title, it) } }
    // While saving, Back waits: closing now would let the late result close the next panel.
    BackHandler { if (saving) Unit else if (confirmDelete) confirmDelete = false else onDismiss() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    TaskPanelFrame(tag, heading, modifier) {
        if (confirmDelete && onDelete != null) {
            // The saved title, readable: a disabled field is almost black on this panel.
            Text(initialTitle, color = Color.White, fontSize = 16.sp, modifier = Modifier.testTag("${tag}_delete_title"))
            Text(stringResource(R.string.hud_task_delete_confirm), color = Color.White, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { confirmDelete = false }, enabled = !saving, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.source_review_cancel), color = Color.White, fontSize = 13.sp)
                }
                Button(
                    onClick = { run(onDelete) },
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = Danger, contentColor = Ink),
                    modifier = Modifier.weight(1f).testTag("${tag}_delete_confirm"),
                ) { Text(stringResource(R.string.hud_task_delete), fontSize = 13.sp) }
            }
        } else {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; saveError = null },
                enabled = !saving,
                singleLine = true,
                isError = shownError != null,
                label = { Text(stringResource(R.string.source_review_candidate_label)) },
                supportingText = { Text(shownError?.asString() ?: hint) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                colors = reviewFieldColors(),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).testTag("${tag}_input"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.source_review_cancel), color = Color.White, fontSize = 13.sp)
                }
                Button(
                    onClick = { save() },
                    enabled = !saving && inputError == null,
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                    modifier = Modifier.weight(1f).testTag("${tag}_save"),
                ) { Text(stringResource(R.string.hud_add_task_save), fontSize = 13.sp) }
            }
            if (onDelete != null) {
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = !saving,
                    modifier = Modifier.testTag("${tag}_delete"),
                ) { Text(stringResource(R.string.hud_task_delete), color = Danger, fontSize = 13.sp) }
            }
        }
    }
}

/** Small in-HUD confirmation opened by a long press on the compass bar. */
@Composable
private fun RecalibrateNorthPrompt(
    headTracked: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .background(Panel, shape)
            .border(1.dp, Gold.copy(alpha = 0.5f), shape)
            .testTag("hud_recalibrate_prompt")
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.hud_recalibrate_prompt_title),
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(
                if (headTracked) R.string.hud_recalibrate_north_hint else R.string.hud_recalibrate_prompt_sensor_note,
            ),
            color = Muted,
            fontSize = 10.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f).testTag("hud_recalibrate_prompt_cancel"),
            ) { Text(stringResource(R.string.hud_recalibrate_prompt_cancel), color = Color.White, fontSize = 11.sp) }
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                modifier = Modifier.weight(1f).testTag("hud_recalibrate_prompt_confirm"),
            ) { Text(stringResource(R.string.hud_recalibrate_prompt_confirm), fontSize = 11.sp) }
        }
    }
}

/** Per-app language: System default / English / 한국어 / 日本語. */
@Composable
private fun LanguageChoice() {
    val context = LocalContext.current
    // Re-read after any configuration change, including a language picked in system settings.
    val configuration = LocalConfiguration.current
    var selected by remember(configuration) { mutableStateOf(AppLocales.current(context)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { language ->
                    val tag = "hud_language_${language.name.lowercase()}"
                    val label = stringResource(language.labelRes)
                    val onClick = {
                        selected = language
                        AppLocales.apply(context, language)
                    }
                    if (language == selected) {
                        Button(
                            onClick = onClick,
                            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                            modifier = Modifier.weight(1f).testTag(tag),
                        ) { Text(label, fontSize = 11.sp, maxLines = 1) }
                    } else {
                        OutlinedButton(
                            onClick = onClick,
                            modifier = Modifier.weight(1f).testTag(tag),
                        ) { Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(text, color = Muted, fontSize = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun SideChoice(
    selected: HudSide,
    leftLabel: String,
    rightLabel: String,
    tagPrefix: String,
    onSelect: (HudSide) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(HudSide.LEFT to leftLabel, HudSide.RIGHT to rightLabel).forEach { (side, label) ->
            val tag = "${tagPrefix}_${side.name.lowercase()}"
            if (side == selected) {
                Button(
                    onClick = { onSelect(side) },
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                    modifier = Modifier.weight(1f).testTag(tag),
                ) { Text(label, fontSize = 11.sp, maxLines = 1) }
            } else {
                OutlinedButton(
                    onClick = { onSelect(side) },
                    modifier = Modifier.weight(1f).testTag(tag),
                ) { Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun SchedulePanel(
    clockState: State<ZonedDateTime>,
    events: List<Quest>,
    upcomingCount: Int,
    activeNavigationQuestIdentity: QuestIdentity?,
    onNavigate: (Quest) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by clockState
    val now = current.toInstant().toEpochMilli()
    val clock = remember(current) { current.format(DateTimeFormatter.ofPattern("HH:mm")) }
    val nextEvent = nextScheduledEvent(events, now)
    val minutes = minutesUntilNextEvent(events, now)
    Column(
        modifier = modifier
            .background(Color(0x73162A24), RoundedCornerShape(18.dp))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .testTag("hud_schedule_panel")
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.hud_schedule_title),
            color = Mint,
            fontSize = 11.sp,
            letterSpacing = 2.5.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(clock, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            when {
                nextEvent != null && minutes != null ->
                    stringResource(R.string.hud_schedule_next, questTitle(nextEvent), minutes)
                events.isEmpty() -> stringResource(R.string.hud_schedule_empty)
                else -> stringResource(R.string.hud_schedule_none_left)
            },
            color = Gold,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            events.forEach { event ->
                ScheduleRow(
                    event = event,
                    past = (event.scheduledStartEpochMillis ?: Long.MAX_VALUE) <= now,
                    isNavigating = event.identity == activeNavigationQuestIdentity,
                    onNavigate = onNavigate,
                )
            }
        }
        if (upcomingCount > 0) {
            Text(
                pluralStringResource(R.plurals.hud_schedule_upcoming, upcomingCount, upcomingCount),
                color = Muted,
                fontSize = 9.sp,
                letterSpacing = 1.1.sp,
            )
        }
    }
}

@Composable
private fun ScheduleRow(
    event: Quest,
    past: Boolean,
    isNavigating: Boolean,
    onNavigate: (Quest) -> Unit,
) {
    val alpha = if (past) 0.5f else 1f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(12.dp))
            .border(
                width = if (isNavigating) 1.dp else 0.dp,
                color = if (isNavigating) Gold.copy(alpha = 0.75f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            localizedTimeLabel(event.timeLabel),
            color = sourceColor(event.source).copy(alpha = alpha),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.width(46.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                questTitle(event),
                color = Color.White.copy(alpha = 0.92f * alpha),
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            event.locationLabel?.let { location ->
                Text(
                    location,
                    color = Gold.copy(alpha = 0.9f * alpha),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (event.locationLabel != null) {
            TextButton(onClick = { onNavigate(event) }, enabled = !isNavigating) {
                Text(navigateLabel(isNavigating), color = Gold, fontSize = 9.sp)
            }
        }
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
    val sampleParagraphs = stringArrayResource(R.array.reader_sample_paragraphs).toList()
    val paragraphs = remember(clip, sampleParagraphs) { clip?.toReaderParagraphs() ?: sampleParagraphs }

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
            Text(stringResource(R.string.reader_title), color = Mint, fontSize = 11.sp, letterSpacing = 2.5.sp)
            Text(
                clip?.title ?: stringResource(R.string.reader_sample_title),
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
            Text(stringResource(R.string.reader_gesture_hint), color = Muted, fontSize = 10.sp)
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
                Text(stringResource(R.string.reader_back_to_quests), color = Gold, fontSize = 10.sp)
            }
            Button(
                onClick = { store.setMode(state.mode.next()) },
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                modifier = Modifier.weight(1f),
            ) {
                Text(readerModeLabel(state.mode), fontSize = 10.sp, maxLines = 1)
            }
            OutlinedButton(onClick = store::togglePlaying) {
                Text(
                    stringResource(if (state.playing) R.string.reader_pause else R.string.reader_play),
                    color = Color.White,
                    fontSize = 10.sp,
                )
            }
            OutlinedButton(onClick = { store.adjustDepth(-0.1f) }) {
                Text(stringResource(R.string.reader_depth_decrease), color = Muted, fontSize = 10.sp)
            }
            OutlinedButton(onClick = { store.adjustDepth(0.1f) }) {
                Text(stringResource(R.string.reader_depth_increase), color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun CompassRibbon(
    directionState: State<DirectionHud>,
    skinPath: String?,
    skinRevision: Long,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
) {
    val direction = directionState.value
    val longPressLabel = stringResource(R.string.hud_compass_long_press_action)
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
            .then(
                if (onLongPress == null) {
                    Modifier
                } else {
                    Modifier
                        .testTag("hud_compass_ribbon")
                        .pointerInput(onLongPress) { detectTapGestures(onLongPress = { onLongPress() }) }
                        .semantics {
                            onLongClick(label = longPressLabel) {
                                onLongPress()
                                true
                            }
                        }
                },
            )
            .clip(RoundedCornerShape(10.dp))
            .background(Ribbon)
            .border(1.dp, Color.White.copy(alpha = 0.055f), RoundedCornerShape(10.dp)),
    ) {
        loadedSkin?.let { skin ->
            Image(
                bitmap = skin.bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.compass_skin_description),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                alpha = 0.92f,
            )
        }

        val track = CompassTrack(maxWidth.value, COMPASS_HALF_SPAN)
        val measurer = rememberTextMeasurer()
        val marks = remember(direction.degrees) { compassMarks(direction.degrees, COMPASS_HALF_SPAN) }
        Canvas(Modifier.fillMaxWidth().offset(y = 30.dp).height(28.dp)) {
            val labelHeight = 17.dp.toPx()
            for (mark in marks) {
                val x = track.x(mark.offsetDegrees).dp.toPx()
                val color = if (mark.offsetDegrees == 0) Color.White else Muted
                if (mark.hasTick) {
                    val height = if (mark.label != null) 9.dp else 5.dp
                    drawLine(
                        color, Offset(x, size.height - height.toPx()), Offset(x, size.height),
                        strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
                val label = mark.label ?: continue
                val cardinal = compassLabel(mark.bearing) != null
                val layout = measurer.measure(label, style = TextStyle(
                    fontSize = if (cardinal) 14.sp else 10.sp,
                    fontWeight = if (cardinal) FontWeight.Bold else FontWeight.Medium,
                ))
                val fit = minOf(1f, track.labelWidth.dp.toPx() / layout.size.width, labelHeight / layout.size.height)
                withTransform({
                    translate(x - layout.size.width * fit / 2f, (labelHeight - layout.size.height * fit) / 2f)
                    scale(fit, fit, pivot = Offset.Zero)
                }) { drawText(layout, color = color) }
            }
        }

        Canvas(Modifier.align(Alignment.TopCenter).padding(top = 17.dp).width(24.dp).height(11.dp)) {
            drawLine(Gold, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 4f)
            drawCircle(Gold, 5f, Offset(size.width / 2f, size.height))
        }

        val relative = relativeBearingDegrees(direction.degrees, direction.targetBearingDegrees)
        val marker = compassTargetMarker(relative, COMPASS_HALF_SPAN)
        val markerCenter = track.x(marker.offsetDegrees).dp
        val markerWidth = minOf(76.dp, maxWidth)
        // Only the distance caption shifts inward on a narrow ribbon. The point stays on its bearing.
        val markerX = (markerCenter - markerWidth / 2).coerceIn(0.dp, maxWidth - markerWidth)
        Column(
            modifier = Modifier.offset(x = markerX).width(markerWidth),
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
                lineHeight = 15.sp,
                maxLines = 1,
                modifier = Modifier.height(16.dp),
                fontWeight = FontWeight.Bold,
            )
            Canvas(Modifier.offset(x = markerCenter - markerX - markerWidth / 2).size(14.dp)) {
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

        // An explicit line height: the theme's 24sp line pushed these captions onto the bottom edge.
        val captionSize = if (maxWidth < 320.dp) 10.sp else 12.sp
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(19.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(when {
                    direction.headTracked -> R.string.compass_head_tracked
                    direction.liveHeading -> R.string.compass_live_sensor
                    else -> R.string.compass_demo_heading
                }),
                modifier = Modifier.weight(1f),
                color = if (direction.liveHeading) Mint else Muted,
                fontSize = captionSize,
                lineHeight = 16.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${direction.heading}  ${normalizeDegrees(direction.degrees)}°",
                color = Color.White,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = localizedDestination(direction.destination).uppercase(),
                modifier = Modifier.weight(1f),
                color = Gold,
                fontSize = captionSize,
                lineHeight = 16.sp,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun MiniMap(directionState: State<DirectionHud>, modifier: Modifier = Modifier) {
    val direction = directionState.value
    var closeRange by rememberSaveable { mutableStateOf(false) }
    val rangeMeters = if (closeRange) 100 else 250
    val relative = relativeBearingDegrees(direction.degrees, direction.targetBearingDegrees)
    val frame = RoundedCornerShape(20.dp)
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = modifier
            .clip(frame)
            .background(Color(0x94101D19))
            .border(2.dp, Color.White.copy(alpha = 0.34f), frame)
            .onSizeChanged { mapSize = it }
            .testTag("hud_minimap")
            .clickable { closeRange = !closeRange },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val half = size.minDimension / 2f
            drawRoundRect(Color.Black.copy(alpha = 0.16f), cornerRadius = CornerRadius(12.dp.toPx()))
            // A quiet 4×4 grid reads as "map" in a square frame; the centre lines are a little stronger.
            for (line in 1..3) {
                val alpha = if (line == 2) 0.22f else 0.12f
                val x = size.width * line / 4f
                val y = size.height * line / 4f
                drawLine(Muted.copy(alpha = alpha), Offset(x, 0f), Offset(x, size.height), 1f)
                drawLine(Muted.copy(alpha = alpha), Offset(0f, y), Offset(size.width, y), 1f)
            }

            val point = squareMiniMapMarker(
                relativeDegrees = relative,
                distanceMeters = direction.distanceMeters,
                rangeMeters = rangeMeters,
                halfSize = half,
                marginPx = 13f,
            )
            val marker = Offset(center.x + point.x, center.y + point.y)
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
        // Heading-up map: the player arrow always points up, so "N" moves round the frame to
        // where north is. Placement-phase offset: heading ticks do not recompose the label.
        Text(
            "N",
            modifier = Modifier
                .align(Alignment.Center)
                .offset {
                    val point = miniMapNorthPoint(
                        headingDegrees = directionState.value.degrees,
                        halfSize = minOf(mapSize.width, mapSize.height) / 2f,
                        // Clears the range label at the bottom edge when facing south.
                        insetPx = 23.dp.toPx(),
                    )
                    IntOffset(point.x.roundToInt(), point.y.roundToInt())
                }
                .testTag("hud_minimap_north"),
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

/** The single quest rail: Today and Next sections of completable (non-Calendar) items. */
@Composable
private fun QuestRail(
    today: List<Quest>,
    next: List<Quest>,
    taskStatus: TaskLoadStatus,
    onComplete: (QuestIdentity) -> Unit,
    onNavigate: (Quest) -> Unit,
    onEdit: (Quest) -> Unit,
    activeNavigationQuestIdentity: QuestIdentity?,
    side: HudSide,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragDistance by remember { mutableFloatStateOf(0f) }
    val questScrollState = rememberScrollState()
    val panelColor = if (expanded) Panel else Color(0x73162A24)
    val innerAlignment = if (side == HudSide.LEFT) Alignment.CenterEnd else Alignment.CenterStart
    val toggleDescription = stringResource(if (expanded) R.string.hud_rail_collapse else R.string.hud_rail_expand)
    val todayLabel = stringResource(R.string.hud_rail_today)
    val nextLabel = stringResource(R.string.hud_rail_next)
    val emptyLabel = stringResource(when (taskStatus) {
        TaskLoadStatus.LOADING -> R.string.hud_rail_tasks_loading
        TaskLoadStatus.UNAVAILABLE -> R.string.hud_rail_tasks_unavailable
        TaskLoadStatus.LIMITED -> R.string.hud_rail_tasks_limited
        TaskLoadStatus.AVAILABLE -> R.string.hud_rail_all_clear
    })
    Column(
        modifier = modifier
            .background(panelColor, RoundedCornerShape(18.dp))
            .border(1.dp, Color.White.copy(alpha = if (expanded) 0.14f else 0.08f), RoundedCornerShape(18.dp))
            .testTag("quest_rail")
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
                                isLeftDrawer = side == HudSide.LEFT,
                                isExpanded = expanded,
                                dragDistance = dragDistance,
                            ),
                        )
                    },
                )
            }
            .padding(if (expanded) 20.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (expanded) 13.dp else 6.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Column {
                Text(
                    stringResource(R.string.hud_rail_title),
                    color = Mint,
                    fontSize = 11.sp,
                    letterSpacing = 2.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(R.string.hud_rail_counts, today.size, next.size),
                    color = Color.White,
                    fontSize = if (expanded) 18.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                modifier = Modifier
                    .align(innerAlignment)
                    .width(48.dp)
                    .height(48.dp)
                    .semantics { contentDescription = toggleDescription }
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
                listOf(todayLabel to today, nextLabel to next).forEach { (label, quests) ->
                    RailSectionHeader(label, quests.size)
                    if (quests.isEmpty()) {
                        Text(
                            emptyLabel,
                            color = Muted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                        )
                    } else {
                        quests.forEach { quest ->
                            QuestCard(
                                quest = quest,
                                isNavigating = quest.identity == activeNavigationQuestIdentity,
                                onComplete = onComplete,
                                onNavigate = onNavigate,
                                onEdit = onEdit,
                            )
                        }
                    }
                }
                if (questScrollState.maxValue > 0) {
                    Text(
                        stringResource(R.string.hud_rail_end),
                        color = Muted,
                        fontSize = 9.sp,
                        letterSpacing = 1.1.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp),
                    )
                }
            }
        } else if (today.isEmpty() && next.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(emptyLabel, color = Muted)
            }
        } else {
            val preview = (today.map { todayLabel to it } + next.map { nextLabel to it }).take(3)
            preview.forEachIndexed { index, (label, quest) ->
                if (index == 0 || preview[index - 1].first != label) {
                    Text(label.uppercase(), color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
                }
                CompactQuestRow(
                    quest,
                    isNavigating = quest.identity == activeNavigationQuestIdentity,
                    onComplete = onComplete,
                )
            }
            val hidden = today.size + next.size - preview.size
            if (hidden > 0) {
                Text(
                    pluralStringResource(R.plurals.hud_rail_more, hidden, hidden),
                    color = Gold.copy(alpha = 0.85f),
                    fontSize = 9.sp,
                    letterSpacing = 1.1.sp,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.hud_rail_drag_hint),
                color = Muted,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                modifier = Modifier.align(if (side == HudSide.LEFT) Alignment.End else Alignment.Start),
            )
        }
    }
}

@Composable
private fun RailSectionHeader(label: String, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label.uppercase(), color = Mint, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
        Text("$count", color = Muted, fontSize = 11.sp)
        Box(Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.1f)))
    }
}

@Composable
private fun CompactQuestRow(quest: Quest, isNavigating: Boolean, onComplete: (QuestIdentity) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (quest.hierarchyDepth > 0) {
            Spacer(Modifier.width((quest.hierarchyDepth.coerceAtMost(3) * 8).dp))
            Text("↳", color = Muted, fontSize = 10.sp)
        }
        QuestCheckbox(quest, onComplete, Modifier.testTag("quest_complete_compact_${quest.id}"))
        if (isNavigating) Box(Modifier.size(8.dp).background(Gold, CircleShape))
        Text(questTitle(quest), color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (quest.directSubtaskCount > 0) {
            Text(
                stringResource(R.string.hud_subtask_short, quest.directSubtaskCount),
                color = Gold.copy(alpha = 0.85f),
                fontSize = 8.sp,
                maxLines = 1,
            )
        }
        if (!quest.userCreated) Text(localizedTimeLabel(quest.timeLabel), color = Muted, fontSize = 9.sp, maxLines = 1)
    }
}

/**
 * Completion checkbox. Checking it runs the existing completion path (remote Tasks completion,
 * reward and failure handling); it shows checked while the completion is syncing.
 */
@Composable
private fun QuestCheckbox(
    quest: Quest,
    onComplete: (QuestIdentity) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (quest.source == QuestSource.CALENDAR) {
        // Calendar events are not completable; keep a neutral marker instead of a checkbox.
        Box(modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(8.dp).background(sourceColor(quest.source), CircleShape))
        }
        return
    }
    val description = stringResource(R.string.hud_complete_checkbox, questTitle(quest))
    Checkbox(
        checked = quest.completionPending,
        onCheckedChange = { checked -> if (checked) onComplete(quest.identity) },
        enabled = !quest.completionPending,
        colors = CheckboxDefaults.colors(
            checkedColor = Mint,
            uncheckedColor = sourceColor(quest.source),
            checkmarkColor = Ink,
            disabledCheckedColor = Mint.copy(alpha = 0.55f),
        ),
        modifier = modifier.semantics { contentDescription = description },
    )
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
        SyncLine(state.syncStatus, state.syncMessage.asString())
        OutlinedButton(
            onClick = onOpenReader,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.hud_open_reader), color = Gold, fontSize = 10.sp)
        }
        OutlinedButton(
            onClick = onOpenConversation,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.hud_create_tasks_from_source), color = Mint, fontSize = 12.sp)
        }
        if (showTaskListFilter) {
            OutlinedButton(
                onClick = onCycleTaskListFilter,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.hud_task_list_filter, taskListFilterLabel),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            state.navigationMessage.asString(),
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
                stringResource(
                    when (state.navigationStatus) {
                        NavigationStatus.RESOLVING_TARGET -> R.string.hud_location_resolving
                        NavigationStatus.REQUESTING_PERMISSION -> R.string.hud_location_permission
                        NavigationStatus.WAITING_FOR_FIX -> R.string.hud_location_waiting
                        NavigationStatus.LIVE -> R.string.hud_location_live
                        NavigationStatus.DENIED -> R.string.hud_location_retry
                        else -> R.string.hud_location_enable
                    },
                ),
                fontSize = 11.sp,
            )
        }
        if (state.activeNavigationQuestIdentity != null) {
            OutlinedButton(
                onClick = onCancelNavigation,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.hud_stop_navigation), color = Gold, fontSize = 11.sp)
            }
        }
        Button(
            onClick = onConnectGoogle,
            enabled = state.syncStatus != SyncStatus.CONNECTING,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
        ) {
            Text(
                stringResource(
                    when (state.syncStatus) {
                        SyncStatus.CONNECTED,
                        SyncStatus.PARTIAL,
                        -> R.string.hud_sync_again
                        SyncStatus.CONNECTING -> R.string.hud_syncing
                        SyncStatus.ERROR -> R.string.hud_reconnect_google
                        SyncStatus.DEMO -> R.string.hud_connect_google
                    },
                ),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onChooseSkin, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.hud_png_skin), fontSize = 11.sp)
            }
            if (hasCustomSkin) {
                OutlinedButton(onClick = onResetSkin) { Text(stringResource(R.string.hud_reset_skin), fontSize = 11.sp) }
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
    onEdit: (Quest) -> Unit,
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
        QuestCheckbox(quest, onComplete, Modifier.testTag("quest_complete_${quest.id}"))
        Column(Modifier.weight(1f)) {
            if (quest.hierarchyDepth > 0) {
                Text(
                    stringResource(R.string.hud_subtask_level, quest.hierarchyDepth),
                    color = Gold.copy(alpha = 0.82f),
                    fontSize = 9.sp,
                    letterSpacing = 0.8.sp,
                )
            } else if (quest.directSubtaskCount > 0) {
                Text(
                    pluralStringResource(R.plurals.hud_subtask_count, quest.directSubtaskCount, quest.directSubtaskCount),
                    color = Gold.copy(alpha = 0.82f),
                    fontSize = 9.sp,
                    letterSpacing = 0.8.sp,
                )
            }
            Text(questTitle(quest), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "${localizedTimeLabel(quest.timeLabel)} · ${questSourceLabel(quest)}",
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
                    stringResource(R.string.hud_completion_pending),
                    color = Gold,
                    fontSize = 10.sp,
                )
            } else if (quest.completionError != null) {
                Text(
                    stringResource(R.string.hud_completion_failed),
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
                        Text(navigateLabel(isNavigating), color = Gold, fontSize = 10.sp)
                    }
                }
                if (quest.isEditable) {
                    val description = stringResource(R.string.hud_task_edit_description, quest.title)
                    TextButton(
                        onClick = { onEdit(quest) },
                        modifier = Modifier.testTag("quest_edit_${quest.id}").semantics { contentDescription = description },
                    ) { Text(stringResource(R.string.hud_task_edit), color = Mint, fontSize = 12.sp) }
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

/** Brief completion notice. The user's own tasks stay a little longer with a way back. */
@Composable
private fun CompletionNotice(
    quest: Quest?,
    onConsumed: () -> Unit,
    onUndo: (QuestIdentity, (UiText?) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Keeps the text while the notice fades out.
    var shown by remember { mutableStateOf(quest) }
    if (quest != null) shown = quest
    var undoing by remember(quest?.identity) { mutableStateOf(false) }
    var undoError by remember(quest?.identity) { mutableStateOf<UiText?>(null) }
    LaunchedEffect(quest?.identity, undoing, undoError) {
        if (quest != null && !undoing) {
            delay(if (quest.isEditable) UNDO_NOTICE_MS else REWARD_NOTICE_MS)
            onConsumed()
        }
    }
    AnimatedVisibility(visible = quest != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val current = shown ?: return@AnimatedVisibility
        Column(
            Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).testTag("hud_complete_notice").padding(12.dp),
        ) {
            Text(stringResource(R.string.hud_quest_complete), color = Gold, fontSize = 12.sp)
            Text(questTitle(current), color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            undoError?.let { Text(it.asString(), color = Danger, fontSize = 11.sp) }
            if (current.isEditable) {
                OutlinedButton(
                    onClick = {
                        undoing = true
                        undoError = null
                        onUndo(current.identity) { error ->
                            undoing = false
                            undoError = error
                            if (error == null) onConsumed()
                        }
                    },
                    enabled = quest != null && !undoing,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("hud_undo_complete"),
                ) { Text(stringResource(R.string.hud_undo), color = Mint, fontSize = 13.sp) }
            }
        }
    }
}

private fun sourceColor(source: QuestSource): Color = when (source) {
    QuestSource.LOCAL -> Gold
    QuestSource.CALENDAR -> Color(0xFF8AB4F8)
    QuestSource.TASKS -> Mint
}

@Composable
private fun taskListFilterLabel(
    options: List<TaskListFilterOption>,
    selectedTaskListId: String?,
): String {
    val option = options.firstOrNull { it.id == selectedTaskListId }
        ?: return stringResource(R.string.hud_task_list_all)
    return taskListTitle(option.id, option.title)
}

@Composable
private fun taskListTitle(listId: String?, title: String): String =
    demoTaskListTitleRes(listId, title)?.let { stringResource(it) } ?: title

@Composable
private fun questSourceLabel(quest: Quest): String {
    val listTitle = quest.remoteListTitle
    return when {
        quest.source == QuestSource.TASKS && !listTitle.isNullOrBlank() ->
            stringResource(R.string.hud_source_tasks_list, taskListTitle(quest.remoteListId, listTitle))
        quest.source == QuestSource.LOCAL ->
            stringResource(if (quest.userCreated) R.string.hud_source_local_mine else R.string.hud_source_sample)
        quest.source == QuestSource.CALENDAR -> stringResource(R.string.hud_source_calendar)
        else -> stringResource(R.string.hud_source_tasks)
    }
}

/** Quest title in the app language for bundled sample quests; real titles are user data. */
@Composable
private fun questTitle(quest: Quest): String =
    demoQuestTitleRes(quest)?.let { stringResource(it) } ?: quest.title

@Composable
private fun localizedTimeLabel(label: String): String = when (label) {
    QuestTimeLabel.TODAY -> stringResource(R.string.quest_time_today)
    QuestTimeLabel.TOMORROW -> stringResource(R.string.quest_time_tomorrow)
    QuestTimeLabel.ALL_DAY -> stringResource(R.string.quest_time_all_day)
    QuestTimeLabel.ANY_TIME -> stringResource(R.string.quest_time_any_time)
    QuestTimeLabel.DUE -> stringResource(R.string.quest_time_due)
    LOCAL_QUEST_LABEL -> stringResource(R.string.quest_time_local_saved)
    else -> label
}

@Composable
private fun localizedDestination(destination: String): String = when (destination) {
    DirectionHudDefaults.DEMO_STUDIO -> stringResource(R.string.nav_demo_studio)
    DirectionHudDefaults.DEMO_WAYPOINT -> stringResource(R.string.nav_demo_waypoint)
    else -> destination
}

@Composable
private fun navigateLabel(isNavigating: Boolean): String =
    stringResource(if (isNavigating) R.string.hud_tracking else R.string.hud_navigate)

@Composable
private fun readerModeLabel(mode: ReaderMode): String = stringResource(
    when (mode) {
        ReaderMode.VERTICAL -> R.string.reader_mode_vertical
        ReaderMode.HORIZONTAL -> R.string.reader_mode_horizontal
        ReaderMode.DEPTH -> R.string.reader_mode_depth
        ReaderMode.CYLINDER -> R.string.reader_mode_cylinder
    },
)
