package com.jugglr.app.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SuggestionTest {
    private val zone = ZoneId.of("America/New_York")

    private fun suggestion(action: String? = "Sign the trip form and pay £8", due: String? = "2026-11-05", subject: String = "Year 3 trip") =
        Suggestion(
            messageId = "m1", threadId = "t42", fromName = "St Mary's Primary", fromAddr = "office@stmarys.example",
            subject = subject, receivedAt = 0, category = "family", priority = 2,
            summary = "The Year 3 trip is on 12 November; consent and £8 are due by 5 November.", action = action, due = due,
        )

    @Test fun summaryBecomesTitleAndDueIsNineThatMorning() {
        val d = suggestion().toDraft(zone)
        assertEquals("The Year 3 trip is on 12 November; consent and £8 are due by 5 November.", d.title)
        assertEquals(ZonedDateTime.of(2026, 11, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli(), d.dueAt)
        assertEquals("gmail:t42", d.sourceRef)
    }

    @Test fun notesHaveActionSenderSubjectAndLink() {
        val notes = suggestion().toDraft(zone).notes
        assertTrue(notes.startsWith("Action: Sign the trip form and pay £8\n"))
        assertTrue(notes.contains("From: St Mary's Primary <office@stmarys.example>"))
        assertTrue(notes.contains("Subject: Year 3 trip"))
        assertTrue(notes.endsWith("https://mail.google.com/mail/u/0/#all/t42"))
    }

    @Test fun withoutActionNotesStartWithSender() {
        val d = suggestion(action = null, due = null).toDraft(zone)
        assertTrue(d.notes.startsWith("From: "))
        assertNull(d.dueAt)
    }

    @Test fun blankSummaryFallsBackToSubjectThenSender() {
        val blank = suggestion().copy(summary = " ")
        assertEquals("Year 3 trip", blank.toDraft(zone).title)
        assertEquals("Email from St Mary's Primary", blank.copy(subject = "").toDraft(zone).title)
    }

    @Test fun badDateIsIgnored() {
        assertNull(suggestion(due = "2026-02-30").toDraft(zone).dueAt)
    }
}
