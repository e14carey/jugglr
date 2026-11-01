package com.jugglr.app.mail

/**
 * One-off fix for tasks added from mail before the summary became the title. Those were titled with
 * the model's action (often one word, "book") or the subject, and their notes read:
 *
 *     <summary>\n\nFrom: <sender>[\nSubject: <subject>]\n<gmail link>
 *
 * ("Subject:" was only written when the title was the action.) This turns them into the current
 * layout (see [Suggestion.toDraft]): the summary as title, the old title kept in the notes as the
 * action or the subject. Anything not in the old layout is left alone.
 */
object MailTitleFix {
    /** The new (title, notes), or null if [notes] isn't in the old layout. */
    fun retitle(title: String, notes: String): Pair<String, String>? {
        if (notes.startsWith("Action: ") || notes.startsWith("From: ")) return null
        val split = notes.indexOf("\n\nFrom: ")
        if (split <= 0) return null
        val summary = notes.substring(0, split).trim()
        if (summary.isEmpty()) return null
        val rest = notes.substring(split + 2) // "From: …[\nSubject: …]\n<link>"
        val newNotes = if (rest.contains("\nSubject: ")) {
            "Action: ${title.trim()}\n$rest"
        } else {
            // The old title was the subject: put it back as a Subject line, before the link.
            val lastLine = rest.lastIndexOf('\n')
            if (lastLine < 0) "$rest\nSubject: ${title.trim()}"
            else rest.substring(0, lastLine) + "\nSubject: ${title.trim()}" + rest.substring(lastLine)
        }
        return summary to newNotes
    }
}
