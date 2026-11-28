package com.aruaru.questhud.data

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleParsingTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")

    @Test
    fun calendarDateTimeUsesViewerDayAndAllDayUsesDeclaredDate() {
        assertEquals(
            LocalDate.of(2026, 8, 11).toEpochDay(),
            calendarEpochDay(
                dateTime = "2026-08-10T23:30:00-04:00",
                date = "",
                timeZone = "",
                displayZone = tokyo,
            ),
        )
        assertEquals(
            LocalDate.of(2026, 8, 10).toEpochDay(),
            calendarEpochDay("", "2026-08-10", "", tokyo),
        )
    }

    @Test
    fun calendarLocalDateTimeHonorsItsDeclaredTimeZone() {
        assertEquals(
            LocalDate.of(2026, 8, 11).toEpochDay(),
            calendarEpochDay(
                dateTime = "2026-08-10T23:30:00",
                date = "",
                timeZone = "America/New_York",
                displayZone = tokyo,
            ),
        )
    }

    @Test
    fun taskDueUsesDateWithoutViewerTimeZoneShift() {
        assertEquals(
            LocalDate.of(2026, 8, 10).toEpochDay(),
            taskEpochDay("2026-08-10T00:00:00.000Z"),
        )
        assertEquals(null, taskEpochDay(""))
        assertEquals(null, taskEpochDay("not-a-date"))
    }

    @Test
    fun calendarStartIsKeptForTimedEventsOnly() {
        assertEquals(
            java.time.OffsetDateTime.parse("2026-08-10T23:30:00-04:00").toInstant().toEpochMilli(),
            calendarStartEpochMillis("2026-08-10T23:30:00-04:00", "", tokyo),
        )
        assertEquals(
            java.time.LocalDateTime.parse("2026-08-10T09:00:00").atZone(ZoneId.of("America/New_York")).toInstant().toEpochMilli(),
            calendarStartEpochMillis("2026-08-10T09:00:00", "America/New_York", tokyo),
        )
        assertEquals(null, calendarStartEpochMillis("", "", tokyo))
        assertEquals(null, calendarStartEpochMillis("not-a-date", "", tokyo))
    }
}
