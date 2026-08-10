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
    val locationLabel: String? = null,
    val scheduledEpochDay: Long? = null,
)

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
