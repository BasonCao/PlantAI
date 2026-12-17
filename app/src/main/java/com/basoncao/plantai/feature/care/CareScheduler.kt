package com.basoncao.plantai.feature.care

/** Pure care-schedule logic, unit-tested without Android. */
object CareScheduler {
    const val DAY_MS: Long = 24L * 60 * 60 * 1000

    /** Next due time strictly after [now], stepping by [intervalDays] from [lastDoneAt]. */
    fun nextDue(lastDoneAt: Long?, intervalDays: Int, now: Long): Long {
        val interval = intervalDays.coerceAtLeast(1) * DAY_MS
        if (lastDoneAt == null) return now + interval
        var due = lastDoneAt + interval
        while (due <= now) due += interval
        return due
    }

    fun isDue(dueAt: Long, now: Long): Boolean = dueAt <= now

    /** Whole days until due; negative when overdue. */
    fun daysUntil(dueAt: Long, now: Long): Long =
        Math.floorDiv(dueAt - now, DAY_MS)
}
