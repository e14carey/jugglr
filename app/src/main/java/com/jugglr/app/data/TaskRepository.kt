package com.jugglr.app.data

import com.jugglr.app.mail.MailTaskDraft
import com.jugglr.app.mail.MailTitleFix
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Side effects that must follow task changes: timer notification, reminder and task alarms, widget. */
interface TaskEffects {
    suspend fun afterChange(changed: List<Task>, removedIds: List<Long>, running: Task?)
}

/**
 * All task mutations go through here so ordering, mode bookkeeping, undo and side effects stay
 * consistent no matter whether the change came from the UI, a voice command or a notification.
 * Every mutation returns an [UndoToken] that [undo] can roll back.
 */
class TaskRepository(
    private val dao: TaskDao,
    private val effects: TaskEffects,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    fun observe(): Flow<List<Task>> = dao.observeAll()

    suspend fun all(): List<Task> = dao.all()

    suspend fun get(id: Long): Task? = dao.get(id)

    suspend fun running(): Task? = dao.running().firstOrNull()

    suspend fun top(mode: Mode, limit: Int): List<Task> = dao.inMode(mode, limit)

    suspend fun add(
        title: String,
        mode: Mode,
        minutes: Int? = null,
        notes: String = "",
        dueAt: Long? = null,
        reminderAt: Long? = null,
        alarmAt: Long? = null,
        sourceRef: String? = null,
    ): Pair<Task, UndoToken> = lock.withLock {
        val now = clock()
        val draft = Task(
            title = title.trim(),
            notes = notes,
            mode = mode,
            sortOrder = (dao.maxOrder(mode) ?: 0) + 1,
            timeLimitMinutes = minutes,
            dueAt = dueAt,
            reminderAt = reminderAt,
            alarmAt = alarmAt.takeIf { mode != Mode.WAITING },
            waitingSince = if (mode == Mode.WAITING) now else null,
            createdAt = now,
            completedAt = if (mode == Mode.DONE) now else null,
            sourceRef = sourceRef,
        )
        val task = draft.copy(id = dao.insert(draft))
        effects.afterChange(listOf(task), emptyList(), running())
        task to UndoToken(before = emptyList(), createdIds = listOf(task.id))
    }

    /**
     * Adds an accepted llmr suggestion to the Inbox through [add], so undo, reminders and the widget
     * behave as for any task. Returns null if a task from the same source already exists.
     */
    suspend fun addFromMail(draft: MailTaskDraft): Pair<Task, UndoToken>? {
        if (dao.bySourceRef(draft.sourceRef) != null) return null
        return add(draft.title, Mode.INBOX, notes = draft.notes, dueAt = draft.dueAt, sourceRef = draft.sourceRef)
    }

    /** One-off: retitles tasks added from mail with their summary (see [MailTitleFix]). Returns how many changed. */
    suspend fun retitleMailTasks(): Int = lock.withLock {
        val before = dao.all().filter { it.sourceRef != null }
        val changed = before.mapNotNull { t -> MailTitleFix.retitle(t.title, t.notes)?.let { (title, notes) -> t.copy(title = title, notes = notes) } }
        if (changed.isNotEmpty()) commit(before.filter { b -> changed.any { it.id == b.id } }, changed)
        changed.size
    }

    /** Saves an edited task, applying mode bookkeeping if the mode changed. */
    suspend fun save(edited: Task): UndoToken = mutate(listOf(edited.id)) { now, before ->
        val old = before.single()
        listOf(transition(edited.copy(mode = old.mode), edited.mode, now))
    }

    suspend fun move(id: Long, mode: Mode): UndoToken = mutate(listOf(id)) { now, before ->
        listOf(transition(before.single(), mode, now))
    }

    suspend fun complete(id: Long): UndoToken = move(id, Mode.DONE)

    suspend fun reopen(id: Long): UndoToken = mutate(listOf(id)) { now, before ->
        val task = before.single()
        listOf(transition(task, task.previousMode?.takeIf { it != Mode.DONE } ?: Mode.NOW, now))
    }

    suspend fun moveToEdge(id: Long, top: Boolean): UndoToken = mutate(listOf(id)) { _, before ->
        val task = before.single()
        val order = if (top) (dao.minOrder(task.mode) ?: 0) - 1 else (dao.maxOrder(task.mode) ?: 0) + 1
        listOf(task.copy(sortOrder = order))
    }

    /** Persists a drag-and-drop order: [ids] are the tasks of one mode in their new order. */
    suspend fun reorder(ids: List<Long>): UndoToken = mutate(ids) { _, before ->
        val byId = before.associateBy { it.id }
        ids.mapIndexedNotNull { index, id -> byId[id]?.copy(sortOrder = index.toLong()) }
    }

    suspend fun startTimer(id: Long): UndoToken = lock.withLock {
        val now = clock()
        val others = dao.running().filter { it.id != id }
        val target = dao.get(id) ?: return@withLock UndoToken(emptyList())
        val before = others + target
        // Only one timer runs at a time: starting a task pauses whichever one was running.
        val changed = others.map { it.paused(now) } +
            if (target.isRunning) target else target.copy(timerStartedAt = now)
        commit(before, changed)
    }

    suspend fun pauseTimer(id: Long): UndoToken = mutate(listOf(id)) { now, before ->
        listOf(before.single().paused(now))
    }

    suspend fun resetTimer(id: Long): UndoToken = mutate(listOf(id)) { _, before ->
        listOf(before.single().copy(timerStartedAt = null, totalSpentMs = 0))
    }

    suspend fun setLimit(id: Long, minutes: Int?): UndoToken = mutate(listOf(id)) { _, before ->
        listOf(before.single().copy(timeLimitMinutes = minutes))
    }

    suspend fun setDue(id: Long, dueAt: Long?, remind: Boolean): UndoToken =
        mutate(listOf(id)) { _, before ->
            listOf(before.single().copy(dueAt = dueAt, reminderAt = if (remind) dueAt else null))
        }

    /**
     * Waiting On is for tasks blocked on someone else and never holds an alarm: setting one on a
     * waiting task moves it to Calendar, with the alarm time as its event time if it has none.
     */
    suspend fun setAlarm(id: Long, alarmAt: Long?): UndoToken = mutate(listOf(id)) { now, before ->
        val task = before.single()
        if (alarmAt != null && task.mode == Mode.WAITING) {
            listOf(transition(task, Mode.CALENDAR, now).copy(alarmAt = alarmAt, dueAt = task.dueAt ?: alarmAt))
        } else {
            listOf(task.copy(alarmAt = alarmAt))
        }
    }

    /** One-off: moves waiting tasks with a future alarm to Calendar. Returns how many moved. */
    suspend fun moveWaitingAlarmsToCalendar(): Int = lock.withLock {
        val now = clock()
        val before = dao.all().filter { it.mode == Mode.WAITING && (it.alarmAt ?: 0) > now }
        val changed = before.map { t ->
            transition(t, Mode.CALENDAR, now).copy(alarmAt = t.alarmAt, dueAt = t.dueAt ?: t.alarmAt)
        }
        if (changed.isNotEmpty()) commit(before, changed)
        changed.size
    }

    suspend fun delete(id: Long): UndoToken = remove { listOfNotNull(dao.get(id)) }

    suspend fun clearDone(): UndoToken = remove { dao.all().filter { it.mode == Mode.DONE } }

    suspend fun undo(token: UndoToken) = lock.withLock {
        if (token.createdIds.isNotEmpty()) dao.deleteIds(token.createdIds)
        if (token.before.isNotEmpty()) dao.upsert(token.before)
        effects.afterChange(token.before, token.createdIds, running())
    }

    private suspend fun mutate(
        ids: List<Long>,
        change: suspend (now: Long, before: List<Task>) -> List<Task>,
    ): UndoToken = lock.withLock {
        val before = dao.get(ids)
        if (before.size != ids.toSet().size) return@withLock UndoToken(emptyList())
        commit(before, change(clock(), before))
    }

    private suspend fun commit(before: List<Task>, changed: List<Task>): UndoToken {
        dao.update(changed)
        effects.afterChange(changed, emptyList(), running())
        return UndoToken(before)
    }

    private suspend fun remove(select: suspend () -> List<Task>): UndoToken = lock.withLock {
        val doomed = select()
        if (doomed.isEmpty()) return@withLock UndoToken(emptyList())
        dao.delete(doomed)
        effects.afterChange(emptyList(), doomed.map { it.id }, running())
        UndoToken(doomed)
    }

    private suspend fun transition(task: Task, mode: Mode, now: Long): Task {
        if (task.mode == mode) return task
        val stopped = if (mode == Mode.DONE) task.paused(now) else task
        return stopped.copy(
            mode = mode,
            previousMode = task.mode,
            sortOrder = (dao.maxOrder(mode) ?: 0) + 1,
            waitingSince = if (mode == Mode.WAITING) now else null,
            completedAt = if (mode == Mode.DONE) now else null,
            // Waiting On never holds an alarm; undo restores it from the snapshot.
            alarmAt = if (mode == Mode.WAITING) null else stopped.alarmAt,
        )
    }
}
