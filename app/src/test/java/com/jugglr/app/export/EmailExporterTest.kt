package com.jugglr.app.export

import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class EmailExporterTest {
    private val zone = ZoneId.of("UTC")
    private fun ms(day: Int, hour: Int, minute: Int = 0) =
        ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun formatsAllLists() {
        val now = ms(25, 17, 30)
        val tasks = listOf(
            Task(id = 1, title = "Make breakfast", mode = Mode.NOW, sortOrder = 2, timeLimitMinutes = 15,
                dueAt = ms(27, 9), reminderAt = ms(27, 9), notes = "eggs\ntoast"),
            Task(id = 2, title = "Stretch", mode = Mode.NOW, sortOrder = 1),
            Task(id = 5, title = "Call the dentist", mode = Mode.INBOX),
            Task(id = 3, title = "Passport renewal", mode = Mode.WAITING, waitingSince = ms(20, 8)),
            Task(id = 6, title = "Haircut", mode = Mode.CALENDAR, sortOrder = 1, dueAt = ms(28, 16)),
            Task(id = 7, title = "Dentist", mode = Mode.CALENDAR, sortOrder = 2, dueAt = ms(27, 15), alarmAt = ms(27, 15)),
            Task(id = 8, title = "Book flights", mode = Mode.CALENDAR, sortOrder = 0),
            Task(id = 4, title = "Make coffee", mode = Mode.DONE, timeLimitMinutes = 10,
                totalSpentMs = 12 * 60_000, completedAt = ms(25, 8)),
        )
        val expected = """
            Jugglr lists — 2026-10-25 17:30

            INBOX (1)
              1. Call the dentist

            NOW (2)
              1. Stretch
              2. Make breakfast  [15 min, due Tue Oct 27 09:00 (reminder)]
                 eggs
                 toast

            WAITING ON (1)
              1. Passport renewal  [waiting since Oct 20]

            SOMEDAY (0)
              —

            CALENDAR (3)
              1. Dentist  [Tue Oct 27 15:00, alarm Tue Oct 27 15:00]
              2. Haircut  [Wed Oct 28 16:00]
              3. Book flights

            DONE (1)
              1. Make coffee  [10 min, 12 min spent, done Oct 25]

        """.trimIndent()
        assertEquals(expected, EmailExporter.format(tasks, now, zone))
    }
}
