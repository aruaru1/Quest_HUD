package com.aruaru.questhud.navigation

internal class LatestNavigationResolution {
    private var nextRequestId = 0L
    private var activeRequestId: Long? = null

    fun begin(): Long {
        val requestId = ++nextRequestId
        activeRequestId = requestId
        return requestId
    }

    fun isCurrent(requestId: Long): Boolean = activeRequestId == requestId

    fun finish(requestId: Long) {
        if (isCurrent(requestId)) activeRequestId = null
    }

    fun cancel(): Boolean {
        val hadActiveRequest = activeRequestId != null
        activeRequestId = null
        return hadActiveRequest
    }
}
