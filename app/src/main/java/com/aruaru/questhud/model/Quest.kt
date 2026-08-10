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
)

data class DirectionHud(
    val heading: String = "NW",
    val degrees: Int = 315,
    val targetBearingDegrees: Int = 330,
    val distanceMeters: Int = 240,
    val destination: String = "Studio",
)

enum class SyncStatus {
    DEMO,
    CONNECTING,
    CONNECTED,
    ERROR,
}

data class QuestHudState(
    val direction: DirectionHud = DirectionHud(),
    val quests: List<Quest> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.DEMO,
    val syncMessage: String = "Sample quests",
    val rewardQuest: Quest? = null,
)
