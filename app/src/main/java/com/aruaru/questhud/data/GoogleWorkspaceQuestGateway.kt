package com.aruaru.questhud.data

import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class GoogleWorkspaceQuestGateway : WorkspaceQuestGateway {
    override suspend fun fetchQuests(accessToken: String): List<Quest> = withContext(Dispatchers.IO) {
        fetchCalendar(accessToken) + fetchTasks(accessToken)
    }

    override suspend fun completeQuest(accessToken: String, quest: Quest) = withContext(Dispatchers.IO) {
        if (quest.source != QuestSource.TASKS) return@withContext
        val listId = quest.remoteListId ?: "@default"
        val endpoint = "https://tasks.googleapis.com/tasks/v1/lists/${encode(listId)}/tasks/${encode(quest.id)}"
        request(endpoint, accessToken, "PATCH", "{\"status\":\"completed\"}")
    }

    private fun fetchCalendar(accessToken: String): List<Quest> {
        val now = Instant.now()
        val tomorrow = now.plusSeconds(24 * 60 * 60)
        val endpoint = buildString {
            append("https://www.googleapis.com/calendar/v3/calendars/primary/events")
            append("?singleEvents=true&orderBy=startTime&maxResults=8")
            append("&timeMin=").append(encode(now.toString()))
            append("&timeMax=").append(encode(tomorrow.toString()))
        }
        val items = JSONObject(request(endpoint, accessToken)).optJSONArray("items") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                val start = item.optJSONObject("start")
                add(
                    Quest(
                        id = item.getString("id"),
                        title = item.optString("summary", "Calendar event"),
                        timeLabel = formatCalendarTime(start),
                        source = QuestSource.CALENDAR,
                        locationLabel = item.optString("location").trim().ifEmpty { null },
                        scheduledEpochDay = calendarEpochDay(
                            dateTime = start?.optString("dateTime").orEmpty(),
                            date = start?.optString("date").orEmpty(),
                            timeZone = start?.optString("timeZone").orEmpty(),
                            displayZone = ZoneId.systemDefault(),
                        ),
                    ),
                )
            }
        }
    }

    private fun fetchTasks(accessToken: String): List<Quest> {
        val endpoint = "https://tasks.googleapis.com/tasks/v1/lists/@default/tasks?showCompleted=false&showHidden=false&maxResults=20"
        val items = JSONObject(request(endpoint, accessToken)).optJSONArray("items") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(
                    Quest(
                        id = item.getString("id"),
                        title = item.optString("title", "Google Task"),
                        timeLabel = formatTaskDue(item.optString("due")),
                        source = QuestSource.TASKS,
                        remoteListId = "@default",
                        scheduledEpochDay = taskEpochDay(item.optString("due")),
                    ),
                )
            }
        }
    }

    private fun request(
        endpoint: String,
        accessToken: String,
        method: String = "GET",
        body: String? = null,
    ): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.bufferedWriter(StandardCharsets.UTF_8).use { it.write(body) }
            }
        }
        return try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IOException("Google Workspace request failed ($status): $payload")
            payload
        } finally {
            connection.disconnect()
        }
    }

    private fun formatCalendarTime(start: JSONObject?): String {
        val dateTime = start?.optString("dateTime").orEmpty()
        if (dateTime.isNotBlank()) {
            return runCatching {
                DateTimeFormatter.ofPattern("HH:mm")
                    .withZone(ZoneId.systemDefault())
                    .format(
                        calendarInstant(
                            dateTime = dateTime,
                            timeZone = start?.optString("timeZone").orEmpty(),
                            displayZone = ZoneId.systemDefault(),
                        ),
                    )
            }.getOrDefault(dateTime.take(5))
        }
        return if (start?.optString("date").isNullOrBlank()) "Today" else "All day"
    }

    private fun formatTaskDue(due: String): String = if (due.isBlank()) {
        "Any time"
    } else {
        runCatching {
            DateTimeFormatter.ofPattern("MMM d")
                .format(OffsetDateTime.parse(due).toLocalDate())
        }.getOrDefault("Due")
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}

internal fun calendarEpochDay(
    dateTime: String,
    date: String,
    timeZone: String,
    displayZone: ZoneId,
): Long? = when {
    dateTime.isNotBlank() -> runCatching {
        calendarInstant(dateTime, timeZone, displayZone)
            .atZone(displayZone)
            .toLocalDate()
            .toEpochDay()
    }.getOrNull()
    date.isNotBlank() -> runCatching { LocalDate.parse(date).toEpochDay() }.getOrNull()
    else -> null
}

internal fun taskEpochDay(due: String): Long? = if (due.isBlank()) {
    null
} else {
    runCatching { OffsetDateTime.parse(due).toLocalDate().toEpochDay() }.getOrNull()
}

internal fun calendarInstant(dateTime: String, timeZone: String, displayZone: ZoneId): Instant =
    runCatching { OffsetDateTime.parse(dateTime).toInstant() }
        .getOrElse {
            LocalDateTime.parse(dateTime)
                .atZone(runCatching { ZoneId.of(timeZone) }.getOrDefault(displayZone))
                .toInstant()
        }
