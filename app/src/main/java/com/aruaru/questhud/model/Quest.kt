package com.aruaru.questhud.model

import com.aruaru.questhud.R
import com.aruaru.questhud.ui.UiText

enum class QuestSource {
    LOCAL,
    CALENDAR,
    TASKS,
}

data class QuestIdentity(
    val source: QuestSource,
    val id: String,
    val remoteListId: String? = null,
) {
    init {
        require(id.isNotBlank()) { "A quest identity requires a non-blank id" }
        require(remoteListId == null || remoteListId.isNotBlank()) {
            "A remote list id cannot be blank"
        }
    }
}

data class Quest(
    val id: String,
    val title: String,
    val timeLabel: String,
    val source: QuestSource,
    val completed: Boolean = false,
    val remoteListId: String? = null,
    val remoteListTitle: String? = null,
    val remoteParentTaskId: String? = null,
    val remotePosition: String? = null,
    val hierarchyDepth: Int = 0,
    val directSubtaskCount: Int = 0,
    val locationLabel: String? = null,
    val scheduledEpochDay: Long? = null,
    /** Start instant of a timed Calendar event; null for all-day events and non-calendar items. */
    val scheduledStartEpochMillis: Long? = null,
    val completionPending: Boolean = false,
    val completionError: String? = null,
    val userCreated: Boolean = false,
) {
    init {
        require(!completed || !completionPending) {
            "A completed quest cannot still have a pending completion"
        }
        require(!completed || completionError == null) {
            "A completed quest cannot still have a completion error"
        }
        require(!completionPending || completionError == null) {
            "A pending completion cannot also have a completion error"
        }
        require(completionError == null || completionError.isNotBlank()) {
            "A completion error cannot be blank"
        }
    }
}

val Quest.identity: QuestIdentity
    get() = QuestIdentity(
        source = source,
        id = id,
        remoteListId = remoteListId,
    )

fun organizeTaskHierarchy(tasks: List<Quest>, visibleSection: Boolean = false): List<Quest> {
    if (tasks.isEmpty()) return emptyList()

    val indexedTasks = tasks.withIndex().toList()
    val byKey = indexedTasks.associateBy { it.value.identity }
    val childrenByParent = indexedTasks.groupBy { indexed ->
        indexed.value.remoteParentTaskId
            ?.let { parentId -> QuestIdentity(QuestSource.TASKS, parentId, indexed.value.remoteListId) }
            ?.takeIf(byKey::containsKey)
    }
    val siblingComparator = compareBy<IndexedValue<Quest>>(
        { it.value.remotePosition == null },
        { it.value.remotePosition.orEmpty() },
        { it.index },
    )
    val visited = mutableSetOf<QuestIdentity>()
    val ordered = mutableListOf<Quest>()

    fun visit(indexed: IndexedValue<Quest>, depth: Int) {
        val key = indexed.value.identity
        if (!visited.add(key)) return
        if (key.source != QuestSource.TASKS) {
            ordered += indexed.value
            return
        }
        val children = childrenByParent[key].orEmpty().sortedWith(siblingComparator)
        ordered += indexed.value.copy(
            hierarchyDepth = depth,
            directSubtaskCount = children.count { child -> child.value.identity !in visited },
        )
        children.forEach { child -> visit(child, depth + 1) }
    }

    // The gateway sorts each list. A filtered section already has its root order, including
    // local items and events. Missing parents carry no indentation on that surface.
    val roots = childrenByParent[null].orEmpty()
    val orderedRoots = if (visibleSection) roots else roots.sortedWith(siblingComparator)
    orderedRoots.forEach { root ->
        val depth = if (visibleSection || root.value.remoteParentTaskId == null) 0 else 1
        visit(root, depth)
    }

    if (visited.size < indexedTasks.size) {
        indexedTasks.sortedWith(siblingComparator).forEach { remaining -> visit(remaining, depth = 0) }
    }
    return ordered
}

data class TaskListFilterOption(
    val id: String,
    val title: String,
)

fun taskListFilterOptions(quests: List<Quest>): List<TaskListFilterOption> = quests
    .asSequence()
    .filter { it.source == QuestSource.TASKS }
    .mapNotNull { quest ->
        val id = quest.remoteListId ?: return@mapNotNull null
        TaskListFilterOption(id = id, title = quest.remoteListTitle?.ifBlank { null } ?: "Tasks")
    }
    .distinctBy(TaskListFilterOption::id)
    .toList()

fun filterQuestsByTaskList(quests: List<Quest>, selectedTaskListId: String?): List<Quest> =
    if (selectedTaskListId == null) {
        quests
    } else {
        quests.filter { quest ->
            quest.source != QuestSource.TASKS || quest.remoteListId == selectedTaskListId
        }
    }

fun nextTaskListFilter(
    currentTaskListId: String?,
    options: List<TaskListFilterOption>,
): String? {
    if (options.isEmpty()) return null
    if (currentTaskListId == null) return options.first().id
    val currentIndex = options.indexOfFirst { it.id == currentTaskListId }
    return if (currentIndex in 0 until options.lastIndex) options[currentIndex + 1].id else null
}

data class QuestSections(
    val today: List<Quest>,
    val next: List<Quest>,
)

fun questSections(quests: List<Quest>, todayEpochDay: Long): QuestSections {
    val active = quests.filterNot { it.completed }
    val (today, next) = active.partition { quest ->
        quest.scheduledEpochDay?.let { it <= todayEpochDay } == true
    }
    return QuestSections(
        today = organizeTaskHierarchy(today, visibleSection = true),
        next = organizeTaskHierarchy(next, visibleSection = true),
    )
}

/** Built-in demo destinations; the UI shows them in the current app language. */
object DirectionHudDefaults {
    const val DEMO_STUDIO = "Studio"
    const val DEMO_WAYPOINT = "Demo waypoint"
}

data class DirectionHud(
    val heading: String = "NW",
    val degrees: Int = 315,
    val targetBearingDegrees: Int = 330,
    val distanceMeters: Int = 240,
    val destination: String = DirectionHudDefaults.DEMO_STUDIO,
    val liveHeading: Boolean = false,
    /** True when [degrees] comes from the glasses' head pose rather than the rotation sensor. */
    val headTracked: Boolean = false,
)

enum class NavigationStatus {
    DEMO,
    RESOLVING_TARGET,
    REQUESTING_PERMISSION,
    WAITING_FOR_FIX,
    LIVE,
    DENIED,
    UNAVAILABLE,
}

enum class SyncStatus {
    DEMO,
    CONNECTING,
    CONNECTED,
    PARTIAL,
    ERROR,
}

enum class TaskLoadStatus { LOADING, AVAILABLE, UNAVAILABLE, LIMITED }

data class QuestHudState(
    val direction: DirectionHud = DirectionHud(),
    val quests: List<Quest> = emptyList(),
    val taskLists: List<TaskListFilterOption> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.DEMO,
    val syncMessage: UiText = UiText.of(R.string.sync_sample_quests),
    val navigationStatus: NavigationStatus = NavigationStatus.DEMO,
    val navigationMessage: UiText = UiText.of(R.string.nav_sensor_demo),
    val activeNavigationQuestIdentity: QuestIdentity? = null,
    val rewardQuest: Quest? = null,
    val taskLoadStatus: TaskLoadStatus = TaskLoadStatus.AVAILABLE,
    val failedTaskListIds: Set<String> = emptySet(),
) {
    fun taskStatusForList(selectedListId: String?): TaskLoadStatus = when {
        taskLoadStatus == TaskLoadStatus.LOADING -> TaskLoadStatus.LOADING
        selectedListId == null && failedTaskListIds.isNotEmpty() -> TaskLoadStatus.UNAVAILABLE
        selectedListId in failedTaskListIds -> TaskLoadStatus.UNAVAILABLE
        else -> taskLoadStatus
    }
}
