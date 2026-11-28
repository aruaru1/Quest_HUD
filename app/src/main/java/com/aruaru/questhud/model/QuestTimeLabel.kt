package com.aruaru.questhud.model

/**
 * Fixed time labels stored in [Quest.timeLabel]. They stay in English in the model and are
 * shown in the current app language by the UI; formatted times such as "09:30" pass through.
 */
object QuestTimeLabel {
    const val TODAY = "Today"
    const val TOMORROW = "Tomorrow"
    const val ALL_DAY = "All day"
    const val ANY_TIME = "Any time"
    const val DUE = "Due"
}
