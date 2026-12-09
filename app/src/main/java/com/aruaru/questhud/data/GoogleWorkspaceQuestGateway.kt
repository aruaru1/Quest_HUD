package com.aruaru.questhud.data

import com.aruaru.questhud.model.QuestTimeLabel
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestSource
import com.aruaru.questhud.model.TaskListFilterOption
import com.aruaru.questhud.model.organizeTaskHierarchy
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

class GoogleWorkspaceQuestGateway : WorkspaceQuestGateway {
    override suspend fun fetchQuests(accessToken: String): WorkspaceQuestSyncResult =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val calendarDeferred = async { runCatching { fetchCalendar(accessToken) } }
                val tasksDeferred = async { runCatching { fetchTasks(accessToken) } }
                val calendar = calendarDeferred.await()
                val tasks = tasksDeferred.await()
                val failedSources = buildSet {
                    if (calendar.isFailure) add(QuestSource.CALENDAR)
                    if (tasks.isFailure) add(QuestSource.TASKS)
                }
                if (failedSources.size == 2) throw IOException("Calendar and Tasks sync failed")

                WorkspaceQuestSyncResult(
                    quests = listOfNotNull(calendar.getOrNull(), tasks.getOrNull())
                        .flatMap(SourceLoad::quests)
                        .distinctBy { quest -> Triple(quest.source, quest.remoteListId, quest.id) },
                    failedSources = failedSources,
                    truncatedSources = buildSet {
                        if (calendar.getOrNull()?.truncated == true) add(QuestSource.CALENDAR)
                        if (tasks.getOrNull()?.truncated == true) add(QuestSource.TASKS)
                    },
                    failedTaskListIds = tasks.getOrNull()?.failedTaskListIds.orEmpty(),
                    taskLists = tasks.getOrNull()?.taskLists.orEmpty(),
                )
            }
        }

    override suspend fun completeQuest(accessToken: String, quest: Quest) = withContext(Dispatchers.IO) {
        if (quest.source != QuestSource.TASKS) return@withContext
        val listId = quest.remoteListId ?: "@default"
        val endpoint = "https://tasks.googleapis.com/tasks/v1/lists/${encode(listId)}/tasks/${encode(quest.id)}"
        request(endpoint, accessToken, "PATCH", "{\"status\":\"completed\"}")
    }

    private fun fetchCalendar(accessToken: String): SourceLoad {
        val now = Instant.now()
        val windowEnd = now.plusSeconds(CALENDAR_WINDOW_DAYS * 24 * 60 * 60L)
        val baseEndpoint = buildString {
            append("https://www.googleapis.com/calendar/v3/calendars/primary/events")
            append("?singleEvents=true&orderBy=startTime&maxResults=").append(CALENDAR_PAGE_SIZE)
            append("&timeMin=").append(encode(now.toString()))
            append("&timeMax=").append(encode(windowEnd.toString()))
        }
        val collected = collectPaginatedItems(MAX_CALENDAR_ITEMS) { pageToken ->
            val response = JSONObject(request(pageEndpoint(baseEndpoint, pageToken), accessToken))
            PaginatedPage(
                items = calendarQuests(response),
                nextPageToken = response.optString("nextPageToken").ifBlank { null },
            )
        }
        return SourceLoad(collected.items, collected.truncated)
    }

    private suspend fun fetchTasks(accessToken: String): SourceLoad = coroutineScope {
        val taskLists = fetchTaskLists(accessToken)
        val semaphore = Semaphore(TASK_LIST_CONCURRENCY)
        val listResults = taskLists.items.map { taskList ->
            async {
                taskList to runCatching {
                    semaphore.withPermit { fetchTasksForList(accessToken, taskList) }
                }
            }
        }.awaitAll()
        val successfulLoads = listResults.mapNotNull { it.second.getOrNull() }
        val allTaskCount = successfulLoads.sumOf { it.quests.size }
        SourceLoad(
            quests = fairShareConcat(successfulLoads.map(SourceLoad::quests), MAX_TASK_ITEMS),
            truncated = taskLists.truncated ||
                successfulLoads.any(SourceLoad::truncated) ||
                allTaskCount > MAX_TASK_ITEMS,
            failedTaskListIds = listResults
                .filter { it.second.isFailure }
                .mapTo(linkedSetOf()) { it.first.id },
            taskLists = taskLists.items,
        )
    }

    private fun fetchTaskLists(accessToken: String): PaginatedItems<TaskListFilterOption> {
        val baseEndpoint = buildString {
            append("https://tasks.googleapis.com/tasks/v1/users/@me/lists")
            append("?maxResults=").append(TASK_LISTS_PAGE_SIZE)
        }
        return collectPaginatedItems(MAX_TASK_LISTS) { pageToken ->
            val response = JSONObject(request(pageEndpoint(baseEndpoint, pageToken), accessToken))
            PaginatedPage(
                items = taskLists(response),
                nextPageToken = response.optString("nextPageToken").ifBlank { null },
            )
        }
    }

    private fun fetchTasksForList(accessToken: String, taskList: TaskListFilterOption): SourceLoad {
        val baseEndpoint = buildString {
            append("https://tasks.googleapis.com/tasks/v1/lists/")
            append(encode(taskList.id))
            append("/tasks?showCompleted=false&showHidden=false&maxResults=").append(TASKS_PAGE_SIZE)
        }
        val collected = collectPaginatedItems(MAX_TASKS_PER_LIST) { pageToken ->
            val response = JSONObject(request(pageEndpoint(baseEndpoint, pageToken), accessToken))
            PaginatedPage(
                items = taskQuests(response, taskList),
                nextPageToken = response.optString("nextPageToken").ifBlank { null },
            )
        }
        return SourceLoad(organizeTaskHierarchy(collected.items), collected.truncated)
    }

    private fun taskLists(response: JSONObject): List<TaskListFilterOption> {
        val items = response.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(
                    TaskListFilterOption(
                        id = item.getString("id"),
                        title = item.optString("title", "Tasks").ifBlank { "Tasks" },
                    ),
                )
            }
        }
    }

    private fun calendarQuests(response: JSONObject): List<Quest> {
        val items = response.optJSONArray("items") ?: return emptyList()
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
                        scheduledStartEpochMillis = calendarStartEpochMillis(
                            dateTime = start?.optString("dateTime").orEmpty(),
                            timeZone = start?.optString("timeZone").orEmpty(),
                            displayZone = ZoneId.systemDefault(),
                        ),
                    ),
                )
            }
        }
    }

    private fun taskQuests(response: JSONObject, taskList: TaskListFilterOption): List<Quest> {
        val items = response.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(
                    Quest(
                        id = item.getString("id"),
                        title = item.optString("title", "Google Task"),
                        timeLabel = formatTaskDue(item.optString("due")),
                        source = QuestSource.TASKS,
                        remoteListId = taskList.id,
                        remoteListTitle = taskList.title,
                        remoteParentTaskId = item.optString("parent").ifBlank { null },
                        remotePosition = item.optString("position").ifBlank { null },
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
            if (status !in 200..299) {
                connection.errorStream?.close()
                throw IOException("Google Workspace request failed ($status)")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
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
        return if (start?.optString("date").isNullOrBlank()) QuestTimeLabel.TODAY else QuestTimeLabel.ALL_DAY
    }

    private fun formatTaskDue(due: String): String = if (due.isBlank()) {
        QuestTimeLabel.ANY_TIME
    } else {
        runCatching {
            DateTimeFormatter.ofPattern("MMM d")
                .format(OffsetDateTime.parse(due).toLocalDate())
        }.getOrDefault(QuestTimeLabel.DUE)
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private fun pageEndpoint(baseEndpoint: String, pageToken: String?): String =
        if (pageToken == null) baseEndpoint else "$baseEndpoint&pageToken=${encode(pageToken)}"

    private data class SourceLoad(
        val quests: List<Quest>,
        val truncated: Boolean,
        val failedTaskListIds: Set<String> = emptySet(),
        val taskLists: List<TaskListFilterOption> = emptyList(),
    )

    private companion object {
        const val CALENDAR_WINDOW_DAYS = 7L
        const val CALENDAR_PAGE_SIZE = 50
        const val TASKS_PAGE_SIZE = 100
        const val TASK_LISTS_PAGE_SIZE = 100
        const val MAX_TASK_LISTS = 20
        const val MAX_TASKS_PER_LIST = 100
        const val MAX_CALENDAR_ITEMS = 100
        const val MAX_TASK_ITEMS = 200
        const val TASK_LIST_CONCURRENCY = 4
    }
}

internal data class PaginatedPage<T>(
    val items: List<T>,
    val nextPageToken: String?,
)

internal data class PaginatedItems<T>(
    val items: List<T>,
    val truncated: Boolean,
)

internal fun <T> collectPaginatedItems(
    maxItems: Int,
    loadPage: (pageToken: String?) -> PaginatedPage<T>,
): PaginatedItems<T> {
    require(maxItems > 0) { "maxItems must be positive" }
    val items = mutableListOf<T>()
    val seenTokens = mutableSetOf<String>()
    var pageToken: String? = null

    while (true) {
        val page = loadPage(pageToken)
        val remaining = maxItems - items.size
        items += page.items.take(remaining)
        if (page.items.size > remaining) return PaginatedItems(items, truncated = true)

        val nextToken = page.nextPageToken?.takeIf(String::isNotBlank)
            ?: return PaginatedItems(items, truncated = false)
        if (items.size >= maxItems || !seenTokens.add(nextToken)) {
            return PaginatedItems(items, truncated = true)
        }
        pageToken = nextToken
    }
}

/**
 * Takes up to [maxItems] items, sharing capacity across groups round-robin (one item
 * per group per round), but keeps each group contiguous and in its own order. Task lists are already in hierarchy order
 * (parent before its subtasks), so a prefix of each list never puts a subtask under a parent
 * from another list in the "all lists" view.
 */
internal fun <T> fairShareConcat(groups: List<List<T>>, maxItems: Int): List<T> {
    require(maxItems >= 0) { "maxItems must not be negative" }
    val quotas = IntArray(groups.size)
    var taken = 0
    var index = 0
    while (taken < maxItems) {
        var added = false
        groups.forEachIndexed { groupIndex, group ->
            if (index < group.size && taken < maxItems) {
                quotas[groupIndex] += 1
                taken += 1
                added = true
            }
        }
        if (!added) break
        index += 1
    }
    return groups.flatMapIndexed { groupIndex, group -> group.take(quotas[groupIndex]) }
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

/** Start instant for timed events; all-day events (date only) have no start time. */
internal fun calendarStartEpochMillis(
    dateTime: String,
    timeZone: String,
    displayZone: ZoneId,
): Long? = if (dateTime.isBlank()) {
    null
} else {
    runCatching { calendarInstant(dateTime, timeZone, displayZone).toEpochMilli() }.getOrNull()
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
