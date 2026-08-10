package com.aruaru.questhud.state

import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.WorkspaceQuestSyncResult
import com.aruaru.questhud.data.demoQuests
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestHudState
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.NavigationStatus
import com.aruaru.questhud.model.SyncStatus
import com.aruaru.questhud.model.taskListFilterOptions
import com.aruaru.questhud.navigation.headingLabel
import com.aruaru.questhud.navigation.normalizeDegrees
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class QuestHudStore(
    private val scope: CoroutineScope,
    private val gateway: WorkspaceQuestGateway,
) {
    private val initialQuests = demoQuests()
    private val mutableState = MutableStateFlow(
        QuestHudState(
            quests = initialQuests,
            taskLists = taskListFilterOptions(initialQuests),
        ),
    )
    val state: StateFlow<QuestHudState> = mutableState.asStateFlow()

    private var accessToken: String? = null
    private var hasWorkspaceData = false

    fun authorizationStarted() {
        mutableState.value = mutableState.value.copy(
            syncStatus = SyncStatus.CONNECTING,
            syncMessage = "Waiting for Google authorization",
        )
    }

    fun authorizationFailed(message: String) {
        mutableState.value = mutableState.value.copy(
            syncStatus = SyncStatus.ERROR,
            syncMessage = message,
        )
    }

    fun updateLiveHeading(degrees: Int) {
        val normalized = normalizeDegrees(degrees)
        mutableState.value = mutableState.value.copy(
            direction = mutableState.value.direction.copy(
                heading = headingLabel(normalized),
                degrees = normalized,
                liveHeading = true,
            ),
            navigationMessage = when (mutableState.value.navigationStatus) {
                NavigationStatus.LIVE -> mutableState.value.navigationMessage
                NavigationStatus.WAITING_FOR_FIX -> "Live heading · waiting for location"
                else -> "Live heading · demo waypoint"
            },
        )
    }

    fun headingUnavailable() {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.UNAVAILABLE,
            navigationMessage = "Heading sensor unavailable · demo navigation",
        )
    }

    fun locationPermissionRequested() {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.REQUESTING_PERMISSION,
            navigationMessage = "Waiting for approximate location permission",
        )
    }

    fun targetResolutionStarted(questId: String, locationLabel: String) {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.RESOLVING_TARGET,
            navigationMessage = "Resolving $locationLabel",
            activeNavigationQuestId = questId,
        )
    }

    fun targetResolutionFailed(message: String) {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.UNAVAILABLE,
            navigationMessage = message,
            activeNavigationQuestId = null,
        )
    }

    fun navigationCancelled() {
        val state = mutableState.value
        mutableState.value = state.copy(
            direction = state.direction.copy(
                targetBearingDegrees = 330,
                distanceMeters = 240,
                destination = "Demo waypoint",
            ),
            navigationStatus = NavigationStatus.DEMO,
            navigationMessage = if (state.direction.liveHeading) {
                "Live heading · demo waypoint"
            } else {
                "Sensor heading · demo waypoint"
            },
            activeNavigationQuestId = null,
        )
    }

    fun locationPermissionDenied() {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.DENIED,
            navigationMessage = "Location denied · live heading only",
        )
    }

    fun locationWaitingForFix() {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.WAITING_FOR_FIX,
            navigationMessage = "Live heading · waiting for location",
        )
    }

    fun locationUnavailable(message: String) {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.UNAVAILABLE,
            navigationMessage = message,
        )
    }

    fun updateLiveWaypoint(
        destination: String,
        targetBearingDegrees: Int,
        distanceMeters: Int,
        isDemo: Boolean,
    ) {
        if (mutableState.value.navigationStatus == NavigationStatus.RESOLVING_TARGET) return
        mutableState.value = mutableState.value.copy(
            direction = mutableState.value.direction.copy(
                targetBearingDegrees = normalizeDegrees(targetBearingDegrees),
                distanceMeters = distanceMeters.coerceAtLeast(0),
                destination = destination,
            ),
            navigationStatus = NavigationStatus.LIVE,
            navigationMessage = if (isDemo) {
                "Live location · ephemeral 240 m waypoint"
            } else {
                "Navigating to $destination"
            },
            activeNavigationQuestId = if (isDemo) null else mutableState.value.activeNavigationQuestId,
        )
    }

    fun sync(accessToken: String) {
        this.accessToken = accessToken
        mutableState.value = mutableState.value.copy(
            syncStatus = SyncStatus.CONNECTING,
            syncMessage = "Loading Calendar and Tasks",
        )
        scope.launch {
            runCatching { gateway.fetchQuests(accessToken) }
                .onSuccess { result ->
                    val state = mutableState.value
                    val retained = if (hasWorkspaceData) {
                        state.quests.filter { quest ->
                            quest.source in result.failedSources ||
                                (quest.source == QuestSource.TASKS && quest.remoteListId in result.failedTaskListIds)
                        }
                    } else {
                        emptyList()
                    }
                    val quests = (result.quests + retained)
                        .distinctBy { quest -> Triple(quest.source, quest.remoteListId, quest.id) }
                    val taskLists = if (hasWorkspaceData && QuestSource.TASKS in result.failedSources) {
                        state.taskLists
                    } else {
                        result.taskLists
                    }
                    hasWorkspaceData = true
                    val isPartial = result.failedSources.isNotEmpty() ||
                        result.truncatedSources.isNotEmpty() ||
                        result.failedTaskListIds.isNotEmpty()
                    mutableState.value = state.copy(
                        quests = quests,
                        taskLists = taskLists,
                        syncStatus = if (isPartial) SyncStatus.PARTIAL else SyncStatus.CONNECTED,
                        syncMessage = workspaceSyncMessage(result, quests.isEmpty()),
                    )
                }
                .onFailure { error -> authorizationFailed(error.message ?: "Google sync failed") }
        }
    }

    fun complete(questId: String) {
        val quest = mutableState.value.quests.firstOrNull { it.id == questId } ?: return
        if (quest.completed) return
        mutableState.value = mutableState.value.copy(
            quests = mutableState.value.quests.map { item ->
                if (item.id == questId) item.copy(completed = true) else item
            },
            rewardQuest = quest,
        )

        val token = accessToken
        if (token != null && quest.source == QuestSource.TASKS) {
            scope.launch {
                runCatching { gateway.completeQuest(token, quest) }
                    .onFailure { error ->
                        mutableState.value = mutableState.value.copy(
                            syncStatus = SyncStatus.ERROR,
                            syncMessage = error.message ?: "Task completion sync failed",
                        )
                    }
            }
        }
    }

    fun consumeReward() {
        mutableState.value = mutableState.value.copy(rewardQuest = null)
    }

    private fun workspaceSyncMessage(result: WorkspaceQuestSyncResult, isEmpty: Boolean): String {
        val issues = buildList {
            result.failedSources.forEach { source -> add("${source.displayName()} unavailable") }
            result.truncatedSources.forEach { source -> add("${source.displayName()} limited") }
            if (result.failedTaskListIds.isNotEmpty()) {
                val count = result.failedTaskListIds.size
                add("$count task list${if (count == 1) "" else "s"} unavailable")
            }
        }
        return when {
            issues.isNotEmpty() -> "Partial · ${issues.joinToString()}"
            isEmpty -> "Connected · no upcoming items"
            else -> "Google Workspace connected"
        }
    }

    private fun QuestSource.displayName(): String = when (this) {
        QuestSource.CALENDAR -> "Calendar"
        QuestSource.TASKS -> "Tasks"
        QuestSource.LOCAL -> "Local"
    }
}
