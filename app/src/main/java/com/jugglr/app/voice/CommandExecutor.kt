package com.jugglr.app.voice

import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.data.TaskRepository
import com.jugglr.app.data.UndoToken

sealed interface Outcome {
    data class Done(val message: String, val undo: UndoToken?) : Outcome
    data class Choose(val command: Command, val candidates: List<Task>) : Outcome
    data class Failed(val message: String) : Outcome
    data class Unrecognized(val text: String) : Outcome
    data object Export : Outcome
}

/** Runs parsed commands against the repository, resolving spoken task names to real tasks. */
class CommandExecutor(private val repo: TaskRepository) {

    suspend fun execute(command: Command, preferredMode: Mode?): Outcome = when (command) {
        is Command.Add -> {
            if (command.title.isBlank()) {
                Outcome.Failed("What should the task be called?")
            } else {
                val (task, undo) = repo.add(command.title, command.mode, command.minutes)
                Outcome.Done("Added “${task.title}” to ${task.mode.label}", undo)
            }
        }
        is Command.AddEvent -> {
            if (command.title.isBlank()) {
                Outcome.Failed("What should the event be called?")
            } else {
                val at = command.at.toInstant().toEpochMilli()
                val (task, undo) = repo.add(command.title, Mode.CALENDAR, dueAt = at, alarmAt = at)
                Outcome.Done(command.copy(title = task.title).describe(), undo)
            }
        }
        Command.Export -> Outcome.Export
        is Command.Unknown -> Outcome.Unrecognized(command.text)
        is Command.PauseTimer -> if (command.target == null) {
            repo.running()?.let { apply(command, it) } ?: Outcome.Failed("No timer is running")
        } else {
            target(command, command.target, preferredMode)
        }
        is Command.StartTimer -> if (command.target == null) {
            Outcome.Failed("Which task should I start?")
        } else {
            target(command, command.target, preferredMode)
        }
        is Command.Move -> target(command, command.target, preferredMode)
        is Command.Reorder -> target(command, command.target, preferredMode)
        is Command.Complete -> target(command, command.target, preferredMode)
        is Command.Delete -> target(command, command.target, preferredMode)
        is Command.SetLimit -> target(command, command.target, preferredMode)
        is Command.SetDue -> target(command, command.target, preferredMode)
        is Command.SetAlarm -> target(command, command.target, preferredMode)
        is Command.ClearAlarm -> target(command, command.target, preferredMode)
    }

    private suspend fun target(command: Command, spoken: String, preferredMode: Mode?): Outcome {
        val includeDone = command is Command.Move || command is Command.Delete
        val tasks = repo.all().filter { includeDone || it.mode != Mode.DONE }
        return when (val match = TaskMatcher.resolve(spoken, tasks, preferredMode)) {
            is TaskMatcher.Result.Single -> apply(command, match.task)
            is TaskMatcher.Result.Ambiguous -> Outcome.Choose(command, match.candidates)
            TaskMatcher.Result.None -> Outcome.Failed("Couldn't find a task matching “$spoken”")
        }
    }

    /** Applies a targeted command to a specific task (after matching or the user picking one). */
    suspend fun apply(command: Command, task: Task): Outcome {
        val title = "“${task.title}”"
        return when (command) {
            is Command.Move -> Outcome.Done(
                "Moved $title to ${command.mode.label}",
                if (command.mode == Mode.DONE) repo.complete(task.id) else repo.move(task.id, command.mode),
            )
            is Command.Reorder -> Outcome.Done(
                "Moved $title to the ${if (command.toTop) "top" else "bottom"}",
                repo.moveToEdge(task.id, command.toTop),
            )
            is Command.StartTimer -> Outcome.Done("Started $title", repo.startTimer(task.id))
            is Command.PauseTimer -> Outcome.Done("Paused $title", repo.pauseTimer(task.id))
            is Command.Complete -> Outcome.Done("Done: $title", repo.complete(task.id))
            is Command.Delete -> Outcome.Done("Deleted $title", repo.delete(task.id))
            is Command.SetLimit -> Outcome.Done(
                "$title set to ${minutesLabel(command.minutes)}",
                repo.setLimit(task.id, command.minutes),
            )
            is Command.SetDue -> Outcome.Done(
                command.copy(target = task.title).describe(),
                repo.setDue(task.id, command.at.toInstant().toEpochMilli(), command.remind),
            )
            is Command.SetAlarm -> Outcome.Done(
                command.copy(target = task.title).describe(),
                repo.setAlarm(task.id, command.at.toInstant().toEpochMilli()),
            )
            is Command.ClearAlarm -> Outcome.Done("Alarm off for $title", repo.setAlarm(task.id, null))
            else -> execute(command, task.mode)
        }
    }
}
