package com.aruaru.questhud.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PaginationTest {
    @Test
    fun collectsEveryPageUntilTokenIsAbsent() {
        val requestedTokens = mutableListOf<String?>()

        val result = collectPaginatedItems(maxItems = 10) { token ->
            requestedTokens += token
            when (token) {
                null -> PaginatedPage(listOf(1, 2), "page-2")
                "page-2" -> PaginatedPage(listOf(3, 4), "page-3")
                else -> PaginatedPage(listOf(5), null)
            }
        }

        assertEquals(listOf(null, "page-2", "page-3"), requestedTokens)
        assertEquals(listOf(1, 2, 3, 4, 5), result.items)
        assertEquals(false, result.truncated)
    }

    @Test
    fun stopsAtSafetyLimitAndReportsTruncation() {
        val result = collectPaginatedItems(maxItems = 4) { token ->
            if (token == null) {
                PaginatedPage(listOf(1, 2, 3), "page-2")
            } else {
                PaginatedPage(listOf(4, 5, 6), "page-3")
            }
        }

        assertEquals(listOf(1, 2, 3, 4), result.items)
        assertEquals(true, result.truncated)
    }

    @Test
    fun repeatedTokenCannotCauseAnInfiniteLoop() {
        var requestCount = 0

        val result = collectPaginatedItems(maxItems = 10) {
            requestCount += 1
            PaginatedPage(listOf(requestCount), "same-token")
        }

        assertEquals(2, requestCount)
        assertEquals(listOf(1, 2), result.items)
        assertEquals(true, result.truncated)
    }

    @Test
    fun roundRobinLimitSharesCapacityAcrossGroups() {
        val result = roundRobinTake(
            groups = listOf(
                listOf("work-1", "work-2", "work-3"),
                listOf("personal-1", "personal-2"),
                listOf("empty-later-1"),
            ),
            maxItems = 5,
        )

        assertEquals(
            listOf("work-1", "personal-1", "empty-later-1", "work-2", "personal-2"),
            result,
        )
    }
}
