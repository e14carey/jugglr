package com.jugglr.app.voice

import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.data.TaskRepository
import com.jugglr.app.data.UndoToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface VoiceState {
    data object Idle : VoiceState
    data object Preparing : VoiceState
    data class Listening(val partial: String, val stopping: Boolean = false) : VoiceState
    /** A command was understood; it runs automatically when the countdown reaches zero. */
    data class Confirm(val heard: String, val command: Command, val secondsLeft: Int) : VoiceState
    data class Editing(val text: String) : VoiceState
    data class Choosing(val command: Command, val candidates: List<Task>) : VoiceState
    data class Unrecognized(val heard: String) : VoiceState
    data class Result(val message: String, val undo: UndoToken?) : VoiceState
    data class Error(val message: String) : VoiceState
}

/**
 * Drives one voice interaction: listen -> parse -> short confirm countdown -> execute. Shared by
 * the in-app voice sheet and the widget's capture activity.
 */
class VoiceSession(
    private val scope: CoroutineScope,
    private val engine: VoskEngine,
    private val repo: TaskRepository,
    private val preferredMode: () -> Mode,
    private val onExport: () -> Unit,
    private val parser: CommandParser = CommandParser(),
) {
    private val executor = CommandExecutor(repo)
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state: StateFlow<VoiceState> = _state.asStateFlow()
    private var job: Job? = null

    fun listen() {
        job?.cancel()
        job = scope.launch {
            try {
                _state.value = VoiceState.Preparing
                engine.prepare()
                _state.value = VoiceState.Listening("")
                var final: String? = null
                engine.listen().collect { heard ->
                    when (heard) {
                        is Heard.Partial -> {
                            val stopping = (_state.value as? VoiceState.Listening)?.stopping ?: false
                            _state.value = VoiceState.Listening(heard.text, stopping)
                        }
                        is Heard.Final -> final = heard.text
                    }
                }
                understand(final.orEmpty())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = VoiceState.Error("Voice input failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** Stops listening and uses what was heard so far. */
    fun stopListening() {
        (_state.value as? VoiceState.Listening)?.let { _state.value = it.copy(stopping = true) }
        engine.stop()
    }

    fun submitText(text: String) {
        job?.cancel()
        understand(text)
    }

    fun edit(text: String) {
        job?.cancel()
        _state.value = VoiceState.Editing(text)
    }

    fun confirmNow() {
        val confirm = _state.value as? VoiceState.Confirm ?: return
        job?.cancel()
        run(confirm.command)
    }

    fun choose(task: Task) {
        val choosing = _state.value as? VoiceState.Choosing ?: return
        job = scope.launch { show(executor.apply(choosing.command, task)) }
    }

    fun addAs(text: String, mode: Mode) {
        val cleaned = Spoken.normalize(text).replaceFirstChar { it.uppercase() }
        run(Command.Add(cleaned, mode))
    }

    fun undo(token: UndoToken) {
        scope.launch { repo.undo(token) }
        _state.value = VoiceState.Idle
    }

    fun cancel() {
        job?.cancel()
        engine.stop()
        _state.value = VoiceState.Idle
    }

    private fun understand(text: String) {
        if (text.isBlank()) {
            _state.value = VoiceState.Error("Didn't catch that")
            return
        }
        val command = parser.parse(text, preferredMode())
        if (command is Command.Unknown) {
            _state.value = VoiceState.Unrecognized(text)
            return
        }
        job = scope.launch {
            for (left in CONFIRM_SECONDS downTo 1) {
                _state.value = VoiceState.Confirm(text, command, left)
                delay(1_000)
            }
            run(command)
        }
    }

    private fun run(command: Command) {
        job = scope.launch { show(executor.execute(command, preferredMode())) }
    }

    private fun show(outcome: Outcome) {
        _state.value = when (outcome) {
            is Outcome.Done -> VoiceState.Result(outcome.message, outcome.undo)
            is Outcome.Choose -> VoiceState.Choosing(outcome.command, outcome.candidates)
            is Outcome.Failed -> VoiceState.Error(outcome.message)
            is Outcome.Unrecognized -> VoiceState.Unrecognized(outcome.text)
            Outcome.Export -> {
                onExport()
                VoiceState.Idle
            }
        }
    }

    companion object {
        const val CONFIRM_SECONDS = 2
    }
}
