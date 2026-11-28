package com.aruaru.questhud.data

import androidx.annotation.StringRes
import com.aruaru.questhud.R
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestTimeLabel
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
        Quest("demo-5", "Polish compass skin", QuestTimeLabel.TOMORROW, QuestSource.LOCAL, scheduledEpochDay = today + 1),
        Quest("demo-6", "Review Calendar locations", QuestTimeLabel.TOMORROW, QuestSource.CALENDAR, scheduledEpochDay = today + 1),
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
            QuestTimeLabel.ANY_TIME,
            QuestSource.TASKS,
            remoteListId = "demo-personal",
            remoteListTitle = "Personal",
            remoteParentTaskId = "demo-7",
            remotePosition = "0001",
            hierarchyDepth = 1,
        ),
    )
}

private val demoQuestTitles: Map<Pair<String, String>, Int> = mapOf(
    ("demo-1" to "Review XR prototype plan") to R.string.demo_quest_1,
    ("demo-2" to "Build spatial HUD shell") to R.string.demo_quest_2,
    ("demo-3" to "Walk and test direction HUD") to R.string.demo_quest_3,
    ("demo-4" to "Verify drawer comfort") to R.string.demo_quest_4,
    ("demo-5" to "Polish compass skin") to R.string.demo_quest_5,
    ("demo-6" to "Review Calendar locations") to R.string.demo_quest_6,
    ("demo-7" to "Plan field test route") to R.string.demo_quest_7,
    ("demo-8" to "Capture comfort notes") to R.string.demo_quest_8,
)

private val demoListTitles: Map<Pair<String, String>, Int> = mapOf(
    ("demo-work" to "Work") to R.string.demo_list_work,
    ("demo-personal" to "Personal") to R.string.demo_list_personal,
)

/**
 * Localized title for a bundled sample quest, or null for real quests. Matching both the id and
 * the bundled English title keeps a remote item that happens to reuse an id untouched.
 */
@StringRes
fun demoQuestTitleRes(quest: Quest): Int? =
    if (quest.userCreated) null else demoQuestTitles[quest.id to quest.title]

/** Localized title for a bundled sample task list, or null for real lists. */
@StringRes
fun demoTaskListTitleRes(listId: String?, title: String?): Int? =
    if (listId == null || title == null) null else demoListTitles[listId to title]
