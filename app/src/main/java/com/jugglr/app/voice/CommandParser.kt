package com.jugglr.app.voice

import com.jugglr.app.data.Mode
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

sealed interface Command {
    data class Add(val title: String, val mode: Mode, val minutes: Int? = null) : Command
    /** A Calendar entry at [at], with an alarm at the same time. */
    data class AddEvent(val title: String, val at: ZonedDateTime) : Command
    data class Move(val target: String, val mode: Mode) : Command
    data class Reorder(val target: String, val toTop: Boolean) : Command
    data class StartTimer(val target: String?) : Command
    data class PauseTimer(val target: String?) : Command
    data class Complete(val target: String) : Command
    data class Delete(val target: String) : Command
    data class SetLimit(val target: String, val minutes: Int) : Command
    data class SetDue(val target: String, val at: ZonedDateTime, val remind: Boolean) : Command
    data class SetAlarm(val target: String, val at: ZonedDateTime) : Command
    data class ClearAlarm(val target: String) : Command
    data object Export : Command
    data class Unknown(val text: String) : Command
}

/** What a command will do, shown before it runs so a misheard command can be corrected. */
fun Command.describe(): String {
    val due = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a")
    return when (this) {
        is Command.Add -> "Add “$title” to ${mode.label}" + (minutes?.let { " · ${minutesLabel(it)}" } ?: "")
        is Command.AddEvent -> "Calendar: “$title” " + at.format(due) + " (alarm)"
        is Command.Move -> "Move “$target” to ${mode.label}"
        is Command.Reorder -> "Move “$target” to the ${if (toTop) "top" else "bottom"}"
        is Command.StartTimer -> if (target == null) "Start the timer" else "Start timer for “$target”"
        is Command.PauseTimer -> if (target == null) "Pause the running timer" else "Pause timer for “$target”"
        is Command.Complete -> "Mark “$target” done"
        is Command.Delete -> "Delete “$target”"
        is Command.SetLimit -> "Set “$target” to ${minutesLabel(minutes)}"
        is Command.SetDue -> (if (remind) "Remind about “$target” " else "“$target” due ") + at.format(due)
        is Command.SetAlarm -> "Alarm for “$target” " + at.format(due)
        is Command.ClearAlarm -> "Turn off the alarm for “$target”"
        Command.Export -> "Email all lists"
        is Command.Unknown -> "“$text”"
    }
}

fun minutesLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/**
 * Rule-based grammar for spoken commands. Rules are tried in order; a phrase that starts with a
 * mode name always adds a task, so titles like "now start the laundry" are not read as commands.
 */
class CommandParser(private val now: () -> ZonedDateTime = { ZonedDateTime.now() }) {

    private val modeWords = "inbox|now|waiting on|waiting for|waiting|wait|some day|someday|later|calendar|done|finished"

    fun parse(text: String): Command {
        val s = Spoken.normalize(text)
        if (s.isEmpty()) return Command.Unknown(text)

        if (Regex("^(export|email|send)( (the |my )?(lists?|tasks?|everything|all))?( by email)?$").matches(s)) {
            return Command.Export
        }

        // "calendar dentist at three pm tomorrow", "schedule haircut friday at nine"
        Regex("^(calendar|schedule)( list)?( an?| the)?( event)? (.+)$").matchEntire(s)?.let { m ->
            val tokens = Spoken.tokens(m.groupValues[5])
            Spoken.trailingWhen(tokens, now())?.let { (rest, at) ->
                if (rest.isNotEmpty()) {
                    return Command.AddEvent(rest.joinToString(" ").replaceFirstChar { it.uppercase() }, at)
                }
            }
            return addCommand(m.groupValues[5], Mode.CALENDAR)
        }

        // "now make breakfast", "someday learn piano", "waiting on the plumber", "inbox call bob"
        Regex("^(inbox|now|waiting on|waiting for|waiting|some day|someday)( list)? (.+)$").matchEntire(s)?.let { m ->
            val mode = modeOf(m.groupValues[1])
            // "waiting on" keeps the person/thing as the title: "waiting on bob" -> "bob"
            return addCommand(m.groupValues[3], mode)
        }

        // "add make breakfast to now", "add taxes to someday"
        Regex("^(add|create|new task) (.+) (to|in|into|on) (the )?($modeWords)( list)?$").matchEntire(s)?.let { m ->
            return addCommand(m.groupValues[2], modeOf(m.groupValues[5]))
        }

        // Before pause and delete, so "stop the alarm for laundry" doesn't pause or delete the laundry task.
        Regex("^(cancel|clear|remove|delete|turn off|stop) (the |my )?alarm (for|on) (.+)$").matchEntire(s)?.let { m ->
            return Command.ClearAlarm(cleanTarget(m.groupValues[4]))
        }

        Regex("^(move|put|send|bump) (.+) (to|into|in|on) (the )?(top|bottom)( of (the )?(list|$modeWords))?$")
            .matchEntire(s)?.let { m ->
                return Command.Reorder(cleanTarget(m.groupValues[2]), toTop = m.groupValues[5] == "top")
            }

        Regex("^(move|put|send|switch|change) (.+) (to|into|in|on|back to) (the )?($modeWords)( list)?$")
            .matchEntire(s)?.let { m ->
                return Command.Move(cleanTarget(m.groupValues[2]), modeOf(m.groupValues[5]))
            }

        Regex("^(start|begin|resume)( (the )?timer)?( on| for)?( (.+))?$").matchEntire(s)?.let { m ->
            return Command.StartTimer(m.groupValues[6].ifBlank { null }?.let(::cleanTarget))
        }

        Regex("^(pause|stop|halt)( (the )?timer)?( on| for)?( (.+))?$").matchEntire(s)?.let { m ->
            return Command.PauseTimer(m.groupValues[6].ifBlank { null }?.let(::cleanTarget))
        }

        Regex("^(mark|check off|tick off|complete|finish|finished|done|completed|i finished|i did) (.+?)( as)?( done| complete| completed| finished)?$")
            .matchEntire(s)?.let { m ->
                return Command.Complete(cleanTarget(m.groupValues[2]))
            }

        Regex("^(delete|remove|trash|drop|cancel) (.+?)( task)?$").matchEntire(s)?.let { m ->
            return Command.Delete(cleanTarget(m.groupValues[2]))
        }

        Regex("^remind me (about |to |of )?(.+)$").matchEntire(s)?.let { m ->
            Spoken.trailingWhen(Spoken.tokens(m.groupValues[2]), now())?.let { (rest, at) ->
                return Command.SetDue(cleanTarget(rest.joinToString(" ")), at, remind = true)
            }
        }

        // "set an alarm for laundry at seven am", "alarm for gym tomorrow at six", "wake me up for gym at six"
        Regex("^((set|add|make) )?(an |the |my )?alarm (for|on) (.+)$|^wake me( up)? (for|to) (.+)$").matchEntire(s)?.let { m ->
            val phrase = m.groupValues[5].ifEmpty { m.groupValues[8] }
            Spoken.trailingWhen(Spoken.tokens(phrase), now())?.let { (rest, at) ->
                return Command.SetAlarm(cleanTarget(rest.joinToString(" ")), at)
            }
        }

        Regex("^(.+?) (is )?due (.+)$").matchEntire(s)?.let { m ->
            Spoken.whenOf(Spoken.tokens(m.groupValues[3]), now())?.let { at ->
                return Command.SetDue(cleanTarget(m.groupValues[1]), at, remind = false)
            }
        }

        Regex("^(add|new task|create|new) (.+)$").matchEntire(s)?.let { m ->
            // No list named: new tasks land in the Inbox.
            return addCommand(m.groupValues[2], Mode.INBOX)
        }

        // "set laundry to forty minutes", "laundry takes an hour", "give taxes two hours"
        Regex("^(set |give )?(.+?) (to|for|takes|will take|at|needs) (.+)$").matchEntire(s)?.let { m ->
            Spoken.duration(Spoken.tokens(m.groupValues[4]))?.let { minutes ->
                return Command.SetLimit(cleanTarget(m.groupValues[2]), minutes)
            }
        }

        return Command.Unknown(text)
    }

    private fun addCommand(phrase: String, mode: Mode): Command.Add {
        val (titleTokens, minutes) = Spoken.trailingDuration(Spoken.tokens(phrase))
        return Command.Add(titleTokens.joinToString(" ").replaceFirstChar { it.uppercase() }, mode, minutes)
    }

    private fun modeOf(word: String): Mode = when (word) {
        "inbox" -> Mode.INBOX
        "now" -> Mode.NOW
        "waiting on", "waiting for", "waiting", "wait" -> Mode.WAITING
        "some day", "someday", "later" -> Mode.SOMEDAY
        "calendar" -> Mode.CALENDAR
        else -> Mode.DONE
    }

    /** Strips filler around a spoken task reference: "the breakfast task" -> "breakfast". */
    private fun cleanTarget(phrase: String): String =
        phrase.trim()
            .replace(Regex("^(the|my|a|an) "), "")
            .replace(Regex(" (task|item|one)$"), "")
            .trim()
}
