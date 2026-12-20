package com.jugglr.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class Mode(val label: String) {
    INBOX("Inbox"),
    NOW("Now"),
    WAITING("Waiting On"),
    SOMEDAY("Someday"),
    // Dated events: dueAt is the event time, alarmAt an optional ring time (cleared once dismissed).
    CALENDAR("Calendar"),
    DONE("Done");

    companion object {
        val active = listOf(INBOX, NOW, WAITING, SOMEDAY, CALENDAR)
    }
}

@Entity(tableName = "tasks", indices = [Index("mode"), Index("sourceRef")])
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val mode: Mode,
    val sortOrder: Long = 0,
    val timeLimitMinutes: Int? = null,
    val dueAt: Long? = null,
    val reminderAt: Long? = null,
    // Audible alarm time, independent of the due date; cleared when dismissed.
    val alarmAt: Long? = null,
    val waitingSince: Long? = null,
    // Wall-clock start of the current timer run; null when the timer is not running.
    val timerStartedAt: Long? = null,
    // Time logged by completed timer runs (excludes the current run).
    val totalSpentMs: Long = 0,
    val createdAt: Long = 0,
    val completedAt: Long? = null,
    // Mode before the last move, used to reopen a completed task where it came from.
    val previousMode: Mode? = null,
    // Where the task came from outside Jugglr, e.g. "gmail:<threadId>" for an llmr suggestion; null otherwise.
    val sourceRef: String? = null,
) {
    val isRunning: Boolean get() = timerStartedAt != null

    fun spentMs(now: Long): Long = totalSpentMs + (timerStartedAt?.let { now - it } ?: 0)

    /** Remaining countdown time, negative when over the limit, or null when the task has no limit. */
    fun remainingMs(now: Long): Long? = timeLimitMinutes?.let { it * 60_000L - spentMs(now) }

    fun paused(now: Long): Task =
        if (timerStartedAt == null) this
        else copy(totalSpentMs = spentMs(now), timerStartedAt = null)
}

/** Everything needed to put the affected tasks back the way they were before a change. */
data class UndoToken(val before: List<Task>, val createdIds: List<Long> = emptyList())
