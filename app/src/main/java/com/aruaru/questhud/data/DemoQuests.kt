package com.aruaru.questhud.data

import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

fun demoQuests(): List<Quest> {
    val todayDate = LocalDate.now()
    val today = todayDate.toEpochDay()
    fun todayAt(hour: Int, minute: Int): Long =
        todayDate.atTime(LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return listOf(
        Quest(
            "demo-1",
            "Review XR prototype plan",
            "09:30",
            QuestSource.CALENDAR,
            locationLabel = "35.6812, 139.7671",
            scheduledEpochDay = today,
            scheduledStartEpochMillis = todayAt(9, 30),
        ),
        Quest(
            "demo-2",
            "Build spatial HUD shell",
            "11:00",
            QuestSource.TASKS,
            remoteListId = "demo-work",
            remoteListTitle = "Work",
            remotePosition = "0001",
            directSubtaskCount = 1,
            scheduledEpochDay = today,
        ),
        Quest(
            "demo-4",
            "Verify drawer comfort",
            "18:00",
            QuestSource.TASKS,
            remoteListId = "demo-work",
            remoteListTitle = "Work",
            remoteParentTaskId = "demo-2",
            remotePosition = "0001",
            hierarchyDepth = 1,
            scheduledEpochDay = today,
        ),
        Quest("demo-3", "Walk and test direction HUD", "15:20", QuestSource.LOCAL, scheduledEpochDay = today),
        Quest("demo-5", "Polish compass skin", "Tomorrow", QuestSource.LOCAL, scheduledEpochDay = today + 1),
        Quest("demo-6", "Review Calendar locations", "Tomorrow", QuestSource.CALENDAR, scheduledEpochDay = today + 1),
        Quest(
            "demo-7",
            "Plan field test route",
            "Aug 12",
            QuestSource.TASKS,
            remoteListId = "demo-personal",
            remoteListTitle = "Personal",
            remotePosition = "0001",
            directSubtaskCount = 1,
            scheduledEpochDay = today + 2,
        ),
        Quest(
            "demo-8",
            "Capture comfort notes",
            "Any time",
            QuestSource.TASKS,
            remoteListId = "demo-personal",
            remoteListTitle = "Personal",
            remoteParentTaskId = "demo-7",
            remotePosition = "0001",
            hierarchyDepth = 1,
        ),
    )
}
