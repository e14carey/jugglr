package com.jugglr.app.calendar

import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the Calendar tab shows. A Calendar entry's event time is its [Task.dueAt]. */
object CalendarAgenda {
    private fun entries(tasks: List<Task>) = tasks.filter { it.mode == Mode.CALENDAR }

    /** The next [limit] Calendar entries after [now], soonest first. */
    fun upcoming(tasks: List<Task>, now: Long, limit: Int = 3): List<Task> =
        entries(tasks).filter { (it.dueAt ?: 0) > now }.sortedBy { it.dueAt }.take(limit)

    /** Dated Calendar entries by local day, each day sorted by time. */
    fun byDay(tasks: List<Task>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, List<Task>> =
        entries(tasks).filter { it.dueAt != null }.sortedBy { it.dueAt }
            .groupBy { Instant.ofEpochMilli(it.dueAt!!).atZone(zone).toLocalDate() }

    /** Calendar entries without a date, listed separately so they are never hidden. */
    fun undated(tasks: List<Task>): List<Task> = entries(tasks).filter { it.dueAt == null }
}
