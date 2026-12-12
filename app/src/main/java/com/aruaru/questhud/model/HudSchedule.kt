package com.aruaru.questhud.model

import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * How the HUD distributes active items: completable work goes to the single quest rail
 * (Today/Next sections), while Calendar events live in the schedule panel.
 */
data class HudQuestSplit(
    val railToday: List<Quest>,
    val railNext: List<Quest>,
    val scheduleToday: List<Quest>,
    val upcomingCalendarCount: Int,
)

/** Timed events follow the viewer's zone. All-day events and Tasks retain their declared dates. */
internal fun hudQuestSplit(quests: List<Quest>, today: ZonedDateTime): HudQuestSplit {
    val format = DateTimeFormatter.ofPattern("HH:mm")
    val localQuests = quests.map { quest ->
        val start = quest.scheduledStartEpochMillis
        if (quest.source != QuestSource.CALENDAR || start == null) return@map quest
        val local = Instant.ofEpochMilli(start).atZone(today.zone)
        quest.copy(scheduledEpochDay = local.toLocalDate().toEpochDay(), timeLabel = local.format(format))
    }
    return hudQuestSplit(localQuests, today.toLocalDate().toEpochDay())
}

fun hudQuestSplit(quests: List<Quest>, todayEpochDay: Long): HudQuestSplit {
    val sections = questSections(quests, todayEpochDay)
    val (calendarToday, railToday) = sections.today.partition { it.source == QuestSource.CALENDAR }
    val (calendarLater, railNext) = sections.next.partition { it.source == QuestSource.CALENDAR }
    return HudQuestSplit(
        railToday = railToday,
        railNext = railNext,
        scheduleToday = sortSchedule(calendarToday),
        upcomingCalendarCount = calendarLater.size,
    )
}

/** All-day (untimed) events first, then by start time; ties keep their original order. */
fun sortSchedule(events: List<Quest>): List<Quest> =
    events.sortedWith(compareBy<Quest>({ it.scheduledStartEpochMillis != null }, { it.scheduledStartEpochMillis ?: 0L }))

/** Whole minutes (rounded up) until the next timed event that has not started yet, or null. */
fun minutesUntilNextEvent(schedule: List<Quest>, nowEpochMillis: Long): Long? {
    val next = nextScheduledEvent(schedule, nowEpochMillis)?.scheduledStartEpochMillis ?: return null
    return (next - nowEpochMillis + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE
}

fun nextScheduledEvent(schedule: List<Quest>, nowEpochMillis: Long): Quest? = schedule
    .filter { (it.scheduledStartEpochMillis ?: Long.MIN_VALUE) > nowEpochMillis }
    .minByOrNull { it.scheduledStartEpochMillis!! }

private const val MILLIS_PER_MINUTE = 60_000L
