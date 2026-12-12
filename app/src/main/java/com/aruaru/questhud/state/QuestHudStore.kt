package com.aruaru.questhud.state

import androidx.annotation.StringRes
import com.aruaru.questhud.R
import com.aruaru.questhud.conversation.ApprovedActionExport
import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.WorkspaceQuestSyncResult
import com.aruaru.questhud.data.demoQuests
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.DirectionHudDefaults
import com.aruaru.questhud.model.QuestHudState
import com.aruaru.questhud.model.QuestIdentity
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.NavigationStatus
import com.aruaru.questhud.model.SyncStatus
import com.aruaru.questhud.model.TaskLoadStatus
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.model.taskListFilterOptions
import com.aruaru.questhud.navigation.headingLabel
import com.aruaru.questhud.navigation.normalizeDegrees
import com.aruaru.questhud.ui.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class QuestHudStore(
    private val scope: CoroutineScope,
    private val gateway: WorkspaceQuestGateway,
) {
    internal var completeLocal: ((QuestIdentity) -> Unit)? = null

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
    private var stableSyncStatus: SyncStatus = SyncStatus.DEMO
    private var stableSyncMessage: UiText = UiText.of(R.string.sync_sample_quests)
    private var syncGeneration = 0L
    private var completionGeneration = 0L
    private var completionAttempt = 0L
    private val completionOverlays = mutableMapOf<QuestIdentity, CompletionOverlay>()
    private val userLocalQuests = linkedMapOf<QuestIdentity, Quest>()

    /** Internal sink; the caller must obtain the current session's final approved exports. */
    internal fun addLocalQuests(sessionId: String, actions: List<ApprovedActionExport>): Int {
        val candidates = com.aruaru.questhud.data.localQuestCandidates(sessionId, actions)
        val additions = candidates.filter { it.identity !in userLocalQuests }
        if (additions.isEmpty()) return 0
        val newestFirst = additions + userLocalQuests.values
        userLocalQuests.clear()
        newestFirst.forEach { userLocalQuests[it.identity] = it }
        mutableState.value = mutableState.value.copy(quests = additions + mutableState.value.quests)
        return additions.size
    }

    internal fun replaceLocalQuests(quests: List<Quest>) {
        userLocalQuests.clear()
        quests.forEach { userLocalQuests[it.identity] = it }
        mutableState.value = mutableState.value.copy(
            quests = quests + mutableState.value.quests.filterNot { it.userCreated && it.source == QuestSource.LOCAL },
        )
    }

    internal fun rewardLocal(identity: QuestIdentity) {
        mutableState.value = mutableState.value.copy(rewardQuest = userLocalQuests[identity])
    }

    fun authorizationStarted() {
        mutableState.value = mutableState.value.copy(
            syncStatus = SyncStatus.CONNECTING,
            syncMessage = UiText.of(R.string.sync_waiting_authorization),
            taskLoadStatus = TaskLoadStatus.LOADING,
        )
    }

    fun authorizationFailed(message: String) = authorizationFailed(UiText.Raw(message))

    fun authorizationFailed(message: UiText) {
        mutableState.value = mutableState.value.copy(
            syncStatus = SyncStatus.ERROR,
            syncMessage = message,
            taskLoadStatus = TaskLoadStatus.UNAVAILABLE,
        )
    }

    fun updateLiveHeading(degrees: Int, fromHead: Boolean = false) {
        val normalized = normalizeDegrees(degrees)
        mutableState.value = mutableState.value.copy(
            direction = mutableState.value.direction.copy(
                heading = headingLabel(normalized),
                degrees = normalized,
                liveHeading = true,
                headTracked = fromHead,
            ),
            // Heading ticks (up to ~30 Hz) only refresh the demo hint. Every other status owns its
            // message (permission denied, resolving, unavailable…) and keeps it until it changes.
            navigationMessage = if (mutableState.value.navigationStatus == NavigationStatus.DEMO) {
                UiText.of(R.string.nav_live_demo)
            } else {
                mutableState.value.navigationMessage
            },
        )
    }

    fun headingUnavailable() {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.UNAVAILABLE,
            navigationMessage = UiText.of(R.string.nav_heading_unavailable),
        )
    }

    fun locationPermissionRequested() {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.REQUESTING_PERMISSION,
            navigationMessage = UiText.of(R.string.nav_waiting_permission),
        )
    }

    fun targetResolutionStarted(questIdentity: QuestIdentity, locationLabel: String) {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.RESOLVING_TARGET,
            navigationMessage = UiText.of(R.string.nav_resolving, locationLabel),
            activeNavigationQuestIdentity = questIdentity,
        )
    }

    fun targetResolutionFailed(message: String) = targetResolutionFailed(UiText.Raw(message))

    fun targetResolutionFailed(message: UiText) {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.UNAVAILABLE,
            navigationMessage = message,
            activeNavigationQuestIdentity = null,
        )
    }

    fun navigationCancelled() {
        val state = mutableState.value
        mutableState.value = state.copy(
            direction = state.direction.copy(
                targetBearingDegrees = 330,
                distanceMeters = 240,
                destination = DirectionHudDefaults.DEMO_WAYPOINT,
            ),
            navigationStatus = NavigationStatus.DEMO,
            navigationMessage = if (state.direction.liveHeading) {
                UiText.of(R.string.nav_live_demo)
            } else {
                UiText.of(R.string.nav_sensor_demo)
            },
            activeNavigationQuestIdentity = null,
        )
    }

    fun locationPermissionDenied() {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.DENIED,
            navigationMessage = UiText.of(R.string.nav_location_denied),
        )
    }

    fun locationWaitingForFix() {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.WAITING_FOR_FIX,
            navigationMessage = UiText.of(R.string.nav_live_waiting),
        )
    }

    fun locationUnavailable(message: String) = locationUnavailable(UiText.Raw(message))

    fun locationUnavailable(message: UiText) {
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
                UiText.of(R.string.nav_live_ephemeral)
            } else {
                UiText.of(R.string.nav_navigating, destination)
            },
            activeNavigationQuestIdentity = if (isDemo) null else mutableState.value.activeNavigationQuestIdentity,
        )
    }

    fun sync(accessToken: String) {
        this.accessToken = accessToken
        val requestedSyncGeneration = ++syncGeneration
        val completionGenerationAtStart = completionGeneration
        val completionFailure = latestCompletionFailure()
        mutableState.value = mutableState.value.copy(
            syncStatus = completionFailure?.let { SyncStatus.ERROR } ?: SyncStatus.CONNECTING,
            syncMessage = completionFailure?.message ?: UiText.of(R.string.sync_loading),
            taskLoadStatus = TaskLoadStatus.LOADING,
        )
        scope.launch {
            try {
                val result = gateway.fetchQuests(accessToken)
                if (requestedSyncGeneration != syncGeneration) return@launch

                val state = mutableState.value
                val retained = if (hasWorkspaceData) {
                    state.quests.filter { quest ->
                        quest.source != QuestSource.LOCAL &&
                            (quest.source in result.failedSources ||
                                (quest.source == QuestSource.TASKS && quest.remoteListId in result.failedTaskListIds))
                    }
                } else {
                    emptyList()
                }
                val fetchedQuests = (result.quests + retained)
                    .distinctBy { quest -> Triple(quest.source, quest.remoteListId, quest.id) }
                val workspaceQuests = reconcileCompletionOverlays(
                    fetchedQuests = fetchedQuests,
                    result = result,
                    completionGenerationAtStart = completionGenerationAtStart,
                )
                val quests = userLocalQuests.values + workspaceQuests
                val taskLists = if (hasWorkspaceData && QuestSource.TASKS in result.failedSources) {
                    state.taskLists
                } else {
                    result.taskLists
                }
                hasWorkspaceData = true
                val isPartial = result.failedSources.isNotEmpty() ||
                    result.truncatedSources.isNotEmpty() ||
                    result.failedTaskListIds.isNotEmpty()
                val syncStatus = if (isPartial) SyncStatus.PARTIAL else SyncStatus.CONNECTED
                val syncMessage = workspaceSyncMessage(result, workspaceQuests.isEmpty())
                stableSyncStatus = syncStatus
                stableSyncMessage = syncMessage
                val completionFailure = latestCompletionFailure()
                mutableState.value = state.copy(
                    quests = quests,
                    taskLists = taskLists,
                    taskLoadStatus = when {
                        QuestSource.TASKS in result.failedSources -> TaskLoadStatus.UNAVAILABLE
                        QuestSource.TASKS in result.truncatedSources -> TaskLoadStatus.LIMITED
                        else -> TaskLoadStatus.AVAILABLE
                    },
                    failedTaskListIds = result.failedTaskListIds,
                    syncStatus = if (completionFailure == null) syncStatus else SyncStatus.ERROR,
                    syncMessage = completionFailure?.message ?: syncMessage,
                )
            } catch (error: CancellationException) {
                currentCoroutineContext().ensureActive()
                if (requestedSyncGeneration == syncGeneration) {
                    authorizationFailed(error.userMessage(R.string.sync_cancelled))
                }
            } catch (error: Throwable) {
                if (requestedSyncGeneration == syncGeneration) {
                    authorizationFailed(error.userMessage(R.string.sync_failed))
                }
            }
        }
    }

    fun complete(identity: QuestIdentity) {
        val quest = mutableState.value.quests.firstOrNull { it.identity == identity } ?: return
        if (quest.completed || quest.completionPending) return

        if (quest.userCreated && quest.source == QuestSource.LOCAL && completeLocal != null) {
            completeLocal!!.invoke(identity)
            return
        }
        val token = accessToken
        // A token can arrive while the rail still contains the bundled sample lists.
        if (hasWorkspaceData && token != null && quest.source == QuestSource.TASKS) {
            val isRetry = quest.completionError != null
            val attempt = ++completionAttempt
            completionOverlays[identity] = CompletionOverlay.Pending(
                quest = quest.copy(completionPending = true, completionError = null),
                generation = ++completionGeneration,
                attempt = attempt,
            )
            val remainingFailure = latestCompletionFailure()
            val state = mutableState.value
            mutableState.value = state.copy(
                quests = state.quests.map { item ->
                    if (item.identity == identity) {
                        item.copy(completionPending = true, completionError = null)
                    } else {
                        item
                    }
                },
                syncStatus = remainingFailure?.let { SyncStatus.ERROR }
                    ?: if (isRetry) stableSyncStatus else state.syncStatus,
                syncMessage = remainingFailure?.message
                    ?: if (isRetry) stableSyncMessage else state.syncMessage,
            )
            scope.launch {
                try {
                    gateway.completeQuest(token, quest)
                    val pending = completionOverlays[identity] as? CompletionOverlay.Pending
                    if (pending?.attempt != attempt) return@launch

                    val state = mutableState.value
                    var completedQuest = quest.copy(
                        completed = true,
                        completionPending = false,
                        completionError = null,
                    )
                    val quests = state.quests.map { item ->
                        if (item.identity == identity) {
                            item.copy(
                                completed = true,
                                completionPending = false,
                                completionError = null,
                            ).also { completedQuest = it }
                        } else {
                            item
                        }
                    }
                    completedQuest = completedQuest.copy(
                        completed = true,
                        completionPending = false,
                        completionError = null,
                    )
                    completionOverlays[identity] = CompletionOverlay.Completed(
                        quest = completedQuest,
                        generation = ++completionGeneration,
                    )
                    val remainingFailure = latestCompletionFailure()
                    mutableState.value = state.copy(
                        quests = quests,
                        rewardQuest = completedQuest,
                        syncStatus = remainingFailure?.let { SyncStatus.ERROR }
                            ?: if (isRetry) stableSyncStatus else state.syncStatus,
                        syncMessage = remainingFailure?.message
                            ?: if (isRetry) stableSyncMessage else state.syncMessage,
                    )
                } catch (error: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    recordCompletionFailure(identity, quest, attempt, error)
                } catch (error: Throwable) {
                    recordCompletionFailure(identity, quest, attempt, error)
                }
            }
        } else {
            val completedQuest = quest.copy(
                completed = true,
                completionPending = false,
                completionError = null,
            )
            if (identity in userLocalQuests) userLocalQuests[identity] = completedQuest
            mutableState.value = mutableState.value.copy(
                quests = mutableState.value.quests.map { item ->
                    if (item.identity == identity) completedQuest else item
                },
                rewardQuest = completedQuest,
            )
        }
    }

    fun consumeReward() {
        mutableState.value = mutableState.value.copy(rewardQuest = null)
    }

    private fun workspaceSyncMessage(result: WorkspaceQuestSyncResult, isEmpty: Boolean): UiText {
        val issues = buildList {
            result.failedSources.forEach { source -> add(UiText.of(R.string.sync_source_unavailable, source.displayName())) }
            result.truncatedSources.forEach { source -> add(UiText.of(R.string.sync_source_limited, source.displayName())) }
            if (result.failedTaskListIds.isNotEmpty()) {
                val count = result.failedTaskListIds.size
                add(UiText.Plural(R.plurals.sync_task_lists_unavailable, count, listOf(count)))
            }
        }
        return when {
            issues.isNotEmpty() -> UiText.of(R.string.sync_partial, UiText.Joined(issues))
            isEmpty -> UiText.of(R.string.sync_connected_empty)
            else -> UiText.of(R.string.sync_connected)
        }
    }

    private fun QuestSource.displayName(): UiText = when (this) {
        QuestSource.CALENDAR -> UiText.of(R.string.source_calendar)
        QuestSource.TASKS -> UiText.of(R.string.source_tasks)
        QuestSource.LOCAL -> UiText.of(R.string.source_local)
    }

    private fun reconcileCompletionOverlays(
        fetchedQuests: List<Quest>,
        result: WorkspaceQuestSyncResult,
        completionGenerationAtStart: Long,
    ): List<Quest> {
        // Only a complete read started after the write settled is authoritative, whether
        // the task is absent or open again. Retained rows from failed lists are not reads.
        completionOverlays.entries.removeAll { (identity, overlay) ->
            overlay !is CompletionOverlay.Pending &&
                overlay.generation <= completionGenerationAtStart &&
                identity.source !in result.failedSources &&
                identity.source !in result.truncatedSources &&
                identity.remoteListId !in result.failedTaskListIds
        }
        val reconciled = fetchedQuests.map { quest ->
            when (val overlay = completionOverlays[quest.identity]) {
                is CompletionOverlay.Pending -> quest.copy(
                    completed = false,
                    completionPending = true,
                    completionError = null,
                )
                is CompletionOverlay.Completed -> quest.copy(
                    completed = true,
                    completionPending = false,
                    completionError = null,
                )
                is CompletionOverlay.Failed -> quest.copy(
                    completed = false,
                    completionPending = false,
                    completionError = overlay.quest.completionError ?: COMPLETION_FAILED_DETAIL,
                )
                null -> quest
            }
        }.toMutableList()
        val fetchedIdentities = fetchedQuests.mapTo(mutableSetOf()) { it.identity }

        completionOverlays.forEach { (identity, overlay) ->
            if (identity !in fetchedIdentities) reconciled += overlay.quest
        }
        return reconciled
    }

    private fun latestCompletionFailure(): CompletionOverlay.Failed? = completionOverlays.values
        .filterIsInstance<CompletionOverlay.Failed>()
        .maxByOrNull(CompletionOverlay.Failed::generation)

    private fun recordCompletionFailure(
        identity: QuestIdentity,
        quest: Quest,
        attempt: Long,
        error: Throwable,
    ) {
        val pending = completionOverlays[identity] as? CompletionOverlay.Pending
        if (pending?.attempt != attempt) return

        val message = error.userMessage(R.string.sync_completion_failed)
        val state = mutableState.value
        val failedQuest = (state.quests.firstOrNull { it.identity == identity } ?: quest)
            .copy(
                completed = false,
                completionPending = false,
                completionError = error.detailOrNull() ?: COMPLETION_FAILED_DETAIL,
            )
        completionOverlays[identity] = CompletionOverlay.Failed(
            quest = failedQuest,
            message = message,
            generation = ++completionGeneration,
        )
        mutableState.value = state.copy(
            quests = state.quests.map { item ->
                if (item.identity == identity) failedQuest else item
            },
            rewardQuest = state.rewardQuest?.takeUnless { it.identity == identity },
            syncStatus = SyncStatus.ERROR,
            syncMessage = message,
        )
    }

    private fun Throwable.detailOrNull(): String? = message?.trim()?.takeIf(String::isNotEmpty)

    /** Platform or remote error text is shown as-is; a localized fallback covers a missing message. */
    private fun Throwable.userMessage(@StringRes fallback: Int): UiText =
        detailOrNull()?.let(UiText::Raw) ?: UiText.of(fallback)

    private sealed interface CompletionOverlay {
        val quest: Quest
        val generation: Long

        data class Pending(
            override val quest: Quest,
            override val generation: Long,
            val attempt: Long,
        ) : CompletionOverlay

        data class Completed(
            override val quest: Quest,
            override val generation: Long,
        ) : CompletionOverlay

        data class Failed(
            override val quest: Quest,
            val message: UiText,
            override val generation: Long,
        ) : CompletionOverlay
    }

    private companion object {
        /** Non-displayed detail kept on a quest when a completion error has no message. */
        const val COMPLETION_FAILED_DETAIL = "Task completion sync failed"
    }
}
