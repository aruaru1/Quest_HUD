package com.aruaru.questhud.model

enum class QuestSource {
    LOCAL,
    CALENDAR,
    TASKS,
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
)

fun organizeTaskHierarchy(tasks: List<Quest>): List<Quest> {
    if (tasks.isEmpty()) return emptyList()

    data class TaskKey(val listId: String?, val taskId: String)

    val indexedTasks = tasks.withIndex().toList()
    val byKey = indexedTasks.associateBy { TaskKey(it.value.remoteListId, it.value.id) }
    val childrenByParent = indexedTasks.groupBy { indexed ->
        indexed.value.remoteParentTaskId
            ?.let { parentId -> TaskKey(indexed.value.remoteListId, parentId) }
            ?.takeIf(byKey::containsKey)
    }
    val siblingComparator = compareBy<IndexedValue<Quest>>(
        { it.value.remotePosition == null },
        { it.value.remotePosition.orEmpty() },
        { it.index },
    )
    val visited = mutableSetOf<TaskKey>()
    val ordered = mutableListOf<Quest>()

    fun visit(indexed: IndexedValue<Quest>, depth: Int) {
        val key = TaskKey(indexed.value.remoteListId, indexed.value.id)
        if (!visited.add(key)) return
        val children = childrenByParent[key].orEmpty().sortedWith(siblingComparator)
        ordered += indexed.value.copy(
            hierarchyDepth = depth,
            directSubtaskCount = children.count { child ->
                TaskKey(child.value.remoteListId, child.value.id) !in visited
            },
        )
        children.forEach { child -> visit(child, depth + 1) }
    }

    childrenByParent[null].orEmpty()
        .sortedWith(siblingComparator)
        .forEach { root ->
            val depth = if (root.value.remoteParentTaskId == null) 0 else 1
            visit(root, depth)
        }

    indexedTasks.sortedWith(siblingComparator).forEach { remaining ->
        visit(remaining, depth = 0)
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
    return QuestSections(today = today, next = next)
}

data class DirectionHud(
    val heading: String = "NW",
    val degrees: Int = 315,
    val targetBearingDegrees: Int = 330,
    val distanceMeters: Int = 240,
    val destination: String = "Studio",
    val liveHeading: Boolean = false,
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

data class QuestHudState(
    val direction: DirectionHud = DirectionHud(),
    val quests: List<Quest> = emptyList(),
    val taskLists: List<TaskListFilterOption> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.DEMO,
    val syncMessage: String = "Sample quests",
    val navigationStatus: NavigationStatus = NavigationStatus.DEMO,
    val navigationMessage: String = "Sensor heading · demo waypoint",
    val activeNavigationQuestId: String? = null,
    val rewardQuest: Quest? = null,
)
