package com.jugglr.app.calendar

import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class CalendarAgendaTest {
    private val zone = ZoneId.of("America/New_York")
    private val now = ZonedDateTime.of(2026, 11, 12, 10, 0, 0, 0, zone)
    private var nextId = 1L

    private fun event(at: ZonedDateTime?, mode: Mode = Mode.CALENDAR, title: String = "e$nextId") =
        Task(id = nextId++, title = title, mode = mode, dueAt = at?.toInstant()?.toEpochMilli())

    @Test fun upcomingIsTheNextThreeSoonestFirst() {
        val events = (6 downTo 1).map { event(now.plusHours(it.toLong()), title = "in $it h") }
        assertEquals(
            listOf("in 1 h", "in 2 h", "in 3 h"),
            CalendarAgenda.upcoming(events, now.toInstant().toEpochMilli()).map { it.title },
        )
    }

    @Test fun upcomingSkipsPastUndatedAndOtherLists() {
        val tasks = listOf(
            event(now.minusMinutes(1), title = "past"),
            event(null, title = "undated"),
            event(now.plusDays(1), mode = Mode.WAITING, title = "waiting"),
            event(now.plusDays(1), mode = Mode.DONE, title = "done"),
            event(now.plusDays(2), title = "next"),
        )
        assertEquals(listOf("next"), CalendarAgenda.upcoming(tasks, now.toInstant().toEpochMilli()).map { it.title })
    }

    @Test fun byDayGroupsByLocalDateAndSortsByTime() {
        val late = event(now.withHour(23).withMinute(30), title = "late")
        val early = event(now.withHour(8), title = "early")
        val afterMidnight = event(now.plusDays(1).withHour(0).withMinute(15), title = "after midnight")
        val days = CalendarAgenda.byDay(listOf(late, afterMidnight, early, event(null)), zone)
        assertEquals(listOf("early", "late"), days[LocalDate.of(2026, 11, 12)]!!.map { it.title })
        assertEquals(listOf("after midnight"), days[LocalDate.of(2026, 11, 13)]!!.map { it.title })
        assertEquals(2, days.size)
    }

    @Test fun undatedEntriesAreKept() {
        val tasks = listOf(event(null, title = "someday soon"), event(now), event(null, mode = Mode.NOW))
        assertEquals(listOf("someday soon"), CalendarAgenda.undated(tasks).map { it.title })
    }
}
