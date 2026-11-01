package com.jugglr.app.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun actionBecomesTitleAndDueIsNineThatMorning() {
        val d = suggestion().toDraft(zone)
        assertEquals("Sign the trip form and pay £8", d.title)
        assertEquals(ZonedDateTime.of(2026, 11, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli(), d.dueAt)
        assertEquals("gmail:t42", d.sourceRef)
    }

    @Test fun notesHaveSummarySenderSubjectAndLink() {
        val notes = suggestion().toDraft(zone).notes
        assertTrue(notes.startsWith("The Year 3 trip is on 12 November"))
        assertTrue(notes.contains("From: St Mary's Primary <office@stmarys.example>"))
        assertTrue(notes.contains("Subject: Year 3 trip"))
        assertTrue(notes.endsWith("https://mail.google.com/mail/u/0/#all/t42"))
    }

    @Test fun withoutActionTheSubjectIsTheTitle() {
        val d = suggestion(action = null, due = null).toDraft(zone)
        assertEquals("Year 3 trip", d.title)
        assertNull(d.dueAt)
        assertFalse("subject isn't repeated in the notes", d.notes.contains("Subject:"))
    }

    @Test fun blankActionAndSubjectFallBackToSender() {
        assertEquals("Email from St Mary's Primary", suggestion(action = " ", subject = "").toDraft(zone).title)
    }

    @Test fun badDateIsIgnored() {
        assertNull(suggestion(due = "2026-02-30").toDraft(zone).dueAt)
    }
}
