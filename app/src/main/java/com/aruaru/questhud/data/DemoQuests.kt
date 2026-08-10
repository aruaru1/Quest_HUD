package com.aruaru.questhud.data

import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource

fun demoQuests(): List<Quest> = listOf(
    Quest(
        "demo-1",
        "Review XR prototype plan",
        "09:30",
        QuestSource.CALENDAR,
        locationLabel = "35.6812, 139.7671",
    ),
    Quest("demo-2", "Build spatial HUD shell", "11:00", QuestSource.TASKS),
    Quest("demo-3", "Walk and test direction HUD", "15:20", QuestSource.LOCAL),
    Quest("demo-4", "Write test notes", "18:00", QuestSource.TASKS),
)
