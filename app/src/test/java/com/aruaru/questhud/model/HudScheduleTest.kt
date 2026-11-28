package com.aruaru.questhud.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HudScheduleTest {
    @Test
    fun calendarItemsMoveToScheduleWhileTasksAndLocalStayOnTheRail() {
        val quests = listOf(
            quest("cal-late", QuestSource.CALENDAR, day = 100, start = 15 * HOUR),
            quest("task-today", QuestSource.TASKS, day = 100),
            quest("cal-early", QuestSource.CALENDAR, day = 100, start = 9 * HOUR),
            quest("local-overdue", QuestSource.LOCAL, day = 99),
            quest("cal-tomorrow", QuestSource.CALENDAR, day = 101, start = 10 * HOUR),
            quest("task-undated", QuestSource.TASKS, day = null),
            quest("task-done", QuestSource.TASKS, day = 100, completed = true),
            quest("cal-all-day", QuestSource.CALENDAR, day = 100, start = null),
        )

        val split = hudQuestSplit(quests, todayEpochDay = 100)

        assertEquals(listOf("task-today", "local-overdue"), split.railToday.map(Quest::id))
        assertEquals(listOf("task-undated"), split.railNext.map(Quest::id))
        assertEquals(listOf("cal-all-day", "cal-early", "cal-late"), split.scheduleToday.map(Quest::id))
        assertEquals(1, split.upcomingCalendarCount)
    }

    @Test
    fun scheduleSortKeepsOriginalOrderForEqualStarts() {
        val events = listOf(
            quest("b", QuestSource.CALENDAR, day = 100, start = 10 * HOUR),
            quest("a", QuestSource.CALENDAR, day = 100, start = 10 * HOUR),
            quest("first", QuestSource.CALENDAR, day = 100, start = 8 * HOUR),
        )

        assertEquals(listOf("first", "b", "a"), sortSchedule(events).map(Quest::id))
    }

    @Test
    fun nextEventMinutesRoundUpAndSkipStartedOrUntimedEvents() {
        val schedule = sortSchedule(
            listOf(
                quest("all-day", QuestSource.CALENDAR, day = 100, start = null),
                quest("started", QuestSource.CALENDAR, day = 100, start = 9 * HOUR),
                quest("soon", QuestSource.CALENDAR, day = 100, start = 10 * HOUR),
                quest("later", QuestSource.CALENDAR, day = 100, start = 12 * HOUR),
            ),
        )
        val now = 10 * HOUR - 90_000L // 1.5 minutes before "soon"

        assertEquals("soon", nextScheduledEvent(schedule, now)?.id)
        assertEquals(2L, minutesUntilNextEvent(schedule, now))
        assertEquals(1L, minutesUntilNextEvent(schedule, 10 * HOUR - 60_000L))
        assertEquals(120L, minutesUntilNextEvent(schedule, 10 * HOUR))
        assertNull(minutesUntilNextEvent(schedule, 12 * HOUR))
        assertNull(nextScheduledEvent(emptyList(), now))
    }

    private fun quest(
        id: String,
        source: QuestSource,
        day: Long?,
        start: Long? = null,
        completed: Boolean = false,
    ) = Quest(
        id = id,
        title = id,
        timeLabel = "Now",
        source = source,
        completed = completed,
        scheduledEpochDay = day,
        scheduledStartEpochMillis = start,
    )

    private companion object {
        const val HOUR = 3_600_000L
    }
}
