package com.aruaru.questhud.state

import com.aruaru.questhud.conversation.ApprovedActionExport
import com.aruaru.questhud.conversation.CandidateTarget
import com.aruaru.questhud.data.WorkspaceQuestGateway
import com.aruaru.questhud.data.WorkspaceQuestSyncResult
import com.aruaru.questhud.data.demoQuests
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestHudState
import com.aruaru.questhud.model.QuestIdentity
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.NavigationStatus
import com.aruaru.questhud.model.SyncStatus
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.model.taskListFilterOptions
import com.aruaru.questhud.navigation.headingLabel
import com.aruaru.questhud.navigation.normalizeDegrees
import java.security.MessageDigest
import java.time.LocalDate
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
    private var stableSyncMessage: String = "Sample quests"
    private var syncGeneration = 0L
    private var completionGeneration = 0L
    private var completionAttempt = 0L
    private val completionOverlays = mutableMapOf<QuestIdentity, CompletionOverlay>()
    private val userLocalQuests = linkedMapOf<QuestIdentity, Quest>()

    /** Internal sink; the caller must obtain the current session's final approved exports. */
    internal fun addLocalQuests(sessionId: String, actions: List<ApprovedActionExport>): Int {
        require(sessionId.isNotBlank()) { "A local quest requires a session id" }
        require(actions.map { it.candidateId }.distinct().size == actions.size) {
            "Local quest candidate ids must be unique within a batch"
        }
        // Validate and construct the entire batch before changing either collection.
        val today = LocalDate.now().toEpochDay()
        val candidates = actions.map { action ->
            require(action.candidateId.isNotBlank()) { "A local quest requires a candidate id" }
            require(action.target == CandidateTarget.QUEST) { "Only Quest exports can become local quests" }
            require(action.text.isNotBlank() && action.text.length <= 200) {
                "Local quest text must contain between 1 and 200 characters"
            }
            require(action.evidenceUtteranceIds.isNotEmpty() &&
                action.evidenceUtteranceIds.all(String::isNotBlank) &&
                action.evidenceUtteranceIds.distinct().size == action.evidenceUtteranceIds.size) {
                "Local quests require nonblank, unique evidence ids"
            }
            val key = "${sessionId.length}:$sessionId${action.candidateId.length}:${action.candidateId}"
            val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            Quest(
                id = "conversation-local-" + digest.joinToString("") { "%02x".format(it) },
                title = action.text,
                timeLabel = "임시 · 화면 완전 종료 시 삭제",
                source = QuestSource.LOCAL,
                scheduledEpochDay = today,
                userCreated = true,
            )
        }
        val additions = candidates.filter { it.identity !in userLocalQuests }
        if (additions.isEmpty()) return 0
        val newestFirst = additions + userLocalQuests.values
        userLocalQuests.clear()
        newestFirst.forEach { userLocalQuests[it.identity] = it }
        mutableState.value = mutableState.value.copy(quests = additions + mutableState.value.quests)
        return additions.size
    }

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

    fun targetResolutionStarted(questIdentity: QuestIdentity, locationLabel: String) {
        mutableState.value = mutableState.value.copy(
            navigationStatus = NavigationStatus.RESOLVING_TARGET,
            navigationMessage = "Resolving $locationLabel",
            activeNavigationQuestIdentity = questIdentity,
        )
    }

    fun targetResolutionFailed(message: String) {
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
                destination = "Demo waypoint",
            ),
            navigationStatus = NavigationStatus.DEMO,
            navigationMessage = if (state.direction.liveHeading) {
                "Live heading · demo waypoint"
            } else {
                "Sensor heading · demo waypoint"
            },
            activeNavigationQuestIdentity = null,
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
            syncMessage = completionFailure?.message ?: "Loading Calendar and Tasks",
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
                    syncStatus = if (completionFailure == null) syncStatus else SyncStatus.ERROR,
                    syncMessage = completionFailure?.message ?: syncMessage,
                )
            } catch (error: CancellationException) {
                currentCoroutineContext().ensureActive()
                if (requestedSyncGeneration == syncGeneration) {
                    authorizationFailed(error.userMessage("Google sync was cancelled"))
                }
            } catch (error: Throwable) {
                if (requestedSyncGeneration == syncGeneration) {
                    authorizationFailed(error.userMessage("Google sync failed"))
                }
            }
        }
    }

    fun complete(identity: QuestIdentity) {
        val quest = mutableState.value.quests.firstOrNull { it.identity == identity } ?: return
        if (quest.completed || quest.completionPending) return

        val token = accessToken
        if (token != null && quest.source == QuestSource.TASKS) {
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

    private fun reconcileCompletionOverlays(
        fetchedQuests: List<Quest>,
        result: WorkspaceQuestSyncResult,
        completionGenerationAtStart: Long,
    ): List<Quest> {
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
                    completionError = overlay.message,
                )
                null -> quest
            }
        }.toMutableList()
        val fetchedIdentities = fetchedQuests.mapTo(mutableSetOf()) { it.identity }

        completionOverlays.toMap().forEach { (identity, overlay) ->
            if (identity in fetchedIdentities) return@forEach

            val sourceSucceeded = identity.source !in result.failedSources &&
                identity.source !in result.truncatedSources &&
                !(identity.source == QuestSource.TASKS && identity.remoteListId in result.failedTaskListIds)
            val completedWasVisibleToSync = overlay is CompletionOverlay.Completed &&
                overlay.generation <= completionGenerationAtStart
            if (sourceSucceeded && completedWasVisibleToSync) {
                completionOverlays.remove(identity)
            } else {
                reconciled += overlay.quest
            }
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

        val message = error.userMessage("Task completion sync failed")
        val state = mutableState.value
        val failedQuest = (state.quests.firstOrNull { it.identity == identity } ?: quest)
            .copy(
                completed = false,
                completionPending = false,
                completionError = message,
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

    private fun Throwable.userMessage(fallback: String): String =
        message?.trim()?.takeIf(String::isNotEmpty) ?: fallback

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
            val message: String,
            override val generation: Long,
        ) : CompletionOverlay
    }
}
