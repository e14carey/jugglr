package com.jugglr.app.mail

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** One important email llmr summarised, offered as a possible Inbox task. */
data class Suggestion(
    val messageId: String,
    val threadId: String,
    val fromName: String,
    val fromAddr: String,
    val subject: String,
    val receivedAt: Long,
    val category: String?,
    /** 1 = today or tomorrow, 2 = this week, 3 = whenever. */
    val priority: Int?,
    val summary: String,
    /** The suggested task, or null when the email needs nothing done. */
    val action: String?,
    /** YYYY-MM-DD, or null. */
    val due: String?,
) {
    val sender: String get() = fromName.ifBlank { fromAddr }

    /** Opens the thread in the Gmail app or browser; Jugglr itself never goes online. */
    val gmailUrl: String get() = "https://mail.google.com/mail/u/0/#all/$threadId"

    val sourceRef: String get() = "gmail:$threadId"

    /**
     * The task Jugglr adds when the suggestion is accepted: the whole summary as the title (the model's
     * action is often a single word like "book"), with the suggested action, sender, subject and a Gmail
     * link in the notes, and the due date at [dueTime] that day.
     */
    fun toDraft(zone: ZoneId = ZoneId.systemDefault(), dueTime: LocalTime = LocalTime.of(9, 0)): MailTaskDraft {
        val title = summary.trim().ifEmpty { null } ?: subject.trim().ifEmpty { "Email from $sender" }
        val notes = buildString {
            action?.trim()?.ifEmpty { null }?.let { append("Action: ").append(it).append("\n") }
            append("From: ")
            append(if (fromName.isBlank()) fromAddr else "$fromName <$fromAddr>")
            if (subject.isNotBlank()) append("\nSubject: ").append(subject.trim())
            append("\n").append(gmailUrl)
        }
        val dueAt = due?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.atTime(dueTime)?.atZone(zone)?.toInstant()?.toEpochMilli()
        return MailTaskDraft(title, notes, dueAt, sourceRef)
    }

}

/** What [com.jugglr.app.data.TaskRepository.addFromMail] needs to create the task. */
data class MailTaskDraft(val title: String, val notes: String, val dueAt: Long?, val sourceRef: String)
