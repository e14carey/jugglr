package com.jugglr.app.export

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.voice.minutesLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object EmailExporter {
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val due = DateTimeFormatter.ofPattern("EEE MMM d HH:mm")
    private val day = DateTimeFormatter.ofPattern("MMM d")

    fun subject(now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "Jugglr lists — ${Instant.ofEpochMilli(now).atZone(zone).format(stamp)}"

    /** Plain-text summary of every list, in on-screen order. */
    fun format(tasks: List<Task>, now: Long, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        fun at(ms: Long, f: DateTimeFormatter) = Instant.ofEpochMilli(ms).atZone(zone).format(f)
        appendLine(subject(now, zone))
        for (mode in Mode.entries) {
            val list = tasks.filter { it.mode == mode }.let { l ->
                when (mode) {
                    Mode.DONE -> l.sortedByDescending { it.completedAt ?: 0 }
                    // Soonest first; undated entries last.
                    Mode.CALENDAR -> l.sortedWith(compareBy(nullsLast()) { it.dueAt })
                    else -> l.sortedBy { it.sortOrder }
                }
            }
            appendLine()
            appendLine("${mode.label.uppercase()} (${list.size})")
            if (list.isEmpty()) appendLine("  —")
            list.forEachIndexed { i, task ->
                val details = buildList {
                    task.timeLimitMinutes?.let { add(minutesLabel(it)) }
                    val spent = task.spentMs(now) / 60_000
                    if (spent > 0) add("$spent min spent")
                    task.dueAt?.let { add((if (mode == Mode.CALENDAR) "" else "due ") + at(it, due) + if (task.reminderAt != null) " (reminder)" else "") }
                    task.alarmAt?.takeIf { mode != Mode.DONE }?.let { add("alarm ${at(it, due)}") }
                    task.waitingSince?.takeIf { mode == Mode.WAITING }?.let { add("waiting since ${at(it, day)}") }
                    task.completedAt?.takeIf { mode == Mode.DONE }?.let { add("done ${at(it, day)}") }
                }
                append("  ${i + 1}. ${task.title}")
                if (details.isNotEmpty()) append("  [${details.joinToString(", ")}]")
                appendLine()
                task.notes.lines().filter { it.isNotBlank() }.forEach { appendLine("     $it") }
            }
        }
    }

    /** Opens the user's mail app with the lists filled in; falls back to the share sheet. */
    fun send(context: Context, tasks: List<Task>, recipient: String) {
        val now = System.currentTimeMillis()
        val subject = subject(now)
        val body = format(tasks, now)
        val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            if (recipient.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(mail)
        } catch (_: ActivityNotFoundException) {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
            context.startActivity(Intent.createChooser(share, "Export lists").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
