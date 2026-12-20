package com.jugglr.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.data.UndoToken
import com.jugglr.app.mail.Suggestion
import com.jugglr.app.voice.VoiceSession
import com.jugglr.app.voice.VoiceState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UiState(
    val tab: Mode = Mode.NOW,
    val tasks: Map<Mode, List<Task>> = emptyMap(),
    /** The task open in the edit sheet; a task with id 0 is a new one. */
    val editing: Task? = null,
    val voiceOpen: Boolean = false,
    val settingsOpen: Boolean = false,
    /** Important email llmr summarised, offered above the Inbox. Empty when llmr isn't installed. */
    val suggestions: List<Suggestion> = emptyList(),
) {
    fun list(mode: Mode): List<Task> = tasks[mode].orEmpty()
}

data class UiMessage(val text: String, val undo: UndoToken? = null)

class TaskViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = app.graph
    private val repo = graph.repository
    private val ui = MutableStateFlow(UiState())
    private val messageChannel = Channel<UiMessage>(Channel.BUFFERED)
    private val exportChannel = Channel<Unit>(Channel.CONFLATED)

    val messages = messageChannel.receiveAsFlow()
    val exportRequests = exportChannel.receiveAsFlow()

    val state: StateFlow<UiState> = combine(ui, repo.observe(), graph.mail.observe()) { s, all, suggestions ->
        s.copy(
            tasks = all.groupBy { it.mode }.mapValues { (mode, list) ->
                if (mode == Mode.DONE) list.sortedByDescending { it.completedAt ?: 0 } else list
            },
            suggestions = suggestions,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    val voice = VoiceSession(
        scope = viewModelScope,
        engine = graph.voice,
        repo = repo,
        preferredMode = { ui.value.tab.takeIf { it != Mode.DONE } ?: Mode.NOW },
        onExport = { closeVoice(); exportChannel.trySend(Unit) },
    )

    init {
        // A finished voice command closes the sheet and reports through the snackbar (with Undo).
        voice.state.onEach { v ->
            if (v is VoiceState.Result) {
                messageChannel.trySend(UiMessage(v.message, v.undo))
                closeVoice()
            }
        }.launchIn(viewModelScope)
        // Load the speech model in the background so the first mic tap is quick.
        viewModelScope.launch { runCatching { graph.voice.prepare() } }
    }

    fun selectTab(mode: Mode) = ui.value.let { ui.value = it.copy(tab = mode) }

    fun openVoice() {
        ui.value = ui.value.copy(voiceOpen = true)
        voice.listen()
    }

    fun closeVoice() {
        voice.cancel()
        ui.value = ui.value.copy(voiceOpen = false)
    }

    fun newTask() {
        ui.value = ui.value.copy(editing = Task(title = "", mode = Mode.INBOX))
    }

    fun edit(task: Task) { ui.value = ui.value.copy(editing = task) }

    fun closeEditor() { ui.value = ui.value.copy(editing = null) }

    fun openSettings(open: Boolean) { ui.value = ui.value.copy(settingsOpen = open) }

    var exportRecipient: String
        get() = graph.settings.exportRecipient
        set(value) { graph.settings.exportRecipient = value }

    fun save(task: Task) = act {
        closeEditor()
        if (task.title.isBlank()) return@act null
        if (task.id == 0L) {
            val (added, undo) = repo.add(
                task.title, task.mode, task.timeLimitMinutes, task.notes, task.dueAt, task.reminderAt, task.alarmAt,
            )
            UiMessage("Added “${added.title}” to ${added.mode.label}", undo)
        } else {
            repo.save(task)
            null
        }
    }

    /** Quick add from the Calendar tab: an entry at [at], ringing then if [alarm] is on. */
    fun addCalendar(title: String, notes: String, at: Long, alarm: Boolean) = act {
        if (title.isBlank()) return@act null
        val (added, undo) = repo.add(
            title, Mode.CALENDAR, notes = notes.trim(), dueAt = at, alarmAt = if (alarm) at else null,
        )
        UiMessage("Added “${added.title}” to Calendar", undo)
    }

    fun move(task: Task, mode: Mode) = act {
        val undo = if (mode == Mode.DONE) repo.complete(task.id) else repo.move(task.id, mode)
        UiMessage("Moved “${task.title}” to ${mode.label}", undo)
    }

    fun toggleDone(task: Task) = act {
        if (task.mode == Mode.DONE) {
            UiMessage("Reopened “${task.title}”", repo.reopen(task.id))
        } else {
            UiMessage("Done: “${task.title}”", repo.complete(task.id))
        }
    }

    fun toEdge(task: Task, top: Boolean) = act { repo.moveToEdge(task.id, top); null }

    fun reorder(ids: List<Long>) = act { repo.reorder(ids); null }

    fun toggleTimer(task: Task) = act {
        if (task.isRunning) repo.pauseTimer(task.id) else repo.startTimer(task.id)
        null
    }

    fun resetTimer(task: Task) = act { UiMessage("Timer reset", repo.resetTimer(task.id)) }

    fun delete(task: Task) = act {
        closeEditor()
        UiMessage("Deleted “${task.title}”", repo.delete(task.id))
    }

    fun clearDone() = act { UiMessage("Cleared done tasks", repo.clearDone()) }

    fun undo(token: UndoToken) = act { repo.undo(token); null }

    /**
     * Adds the suggestion to the Inbox and tells llmr it was accepted, so it isn't offered again.
     * Undo removes the task; the suggestion stays handled in llmr.
     */
    fun addSuggestion(s: Suggestion) = act {
        val added = repo.addFromMail(s.toDraft())
        graph.mail.accept(s.messageId)
        if (added == null) UiMessage("Already in Jugglr") else UiMessage("Added “${added.first.title}” to Inbox", added.second)
    }

    fun dismissSuggestion(s: Suggestion) = act {
        graph.mail.dismiss(s.messageId)
        UiMessage("Dismissed email from ${s.sender}")
    }

    fun requestExport() {
        exportChannel.trySend(Unit)
    }

    private fun act(block: suspend () -> UiMessage?) {
        viewModelScope.launch { block()?.let { messageChannel.send(it) } }
    }
}
