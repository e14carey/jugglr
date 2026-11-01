package com.jugglr.app.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class MailTitleFixTest {
    private val link = "https://mail.google.com/mail/u/0/#all/t42"

    @Test fun actionTitleMovesIntoNotes() {
        val old = "Dentist check-up on Tuesday 3 November at 9:40.\n\nFrom: Smile Dental <r@smile.example>\nSubject: Appointment reminder\n$link"
        val (title, notes) = MailTitleFix.retitle("book", old)!!
        assertEquals("Dentist check-up on Tuesday 3 November at 9:40.", title)
        assertEquals("Action: book\nFrom: Smile Dental <r@smile.example>\nSubject: Appointment reminder\n$link", notes)
    }

    @Test fun subjectTitleBecomesSubjectLine() {
        val old = "Tom asks if you're in for the quiz on Thursday.\n\nFrom: Tom <tom@example.org>\n$link"
        val (title, notes) = MailTitleFix.retitle("pub quiz", old)!!
        assertEquals("Tom asks if you're in for the quiz on Thursday.", title)
        assertEquals("From: Tom <tom@example.org>\nSubject: pub quiz\n$link", notes)
    }

    @Test fun resultMatchesWhatANewSuggestionWouldGive() {
        val s = Suggestion("m", "t42", "Smile Dental", "r@smile.example", "Appointment reminder", 0, "health", 2,
            "Dentist check-up on Tuesday 3 November at 9:40.", "book", null)
        val old = "${s.summary}\n\nFrom: Smile Dental <r@smile.example>\nSubject: Appointment reminder\n$link"
        val fresh = s.toDraft(ZoneId.of("UTC"))
        assertEquals(fresh.title to fresh.notes, MailTitleFix.retitle("book", old))
    }

    @Test fun leavesOtherNotesAlone() {
        assertNull(MailTitleFix.retitle("x", "Action: book\nFrom: a\n$link")) // already new layout
        assertNull(MailTitleFix.retitle("x", "From: a\n$link"))
        assertNull(MailTitleFix.retitle("x", "my own notes"))
        assertNull(MailTitleFix.retitle("x", "\n\nFrom: a"))
    }
}
