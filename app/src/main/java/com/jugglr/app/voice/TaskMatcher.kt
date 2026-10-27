package com.jugglr.app.voice

import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task

/** Finds the task a spoken reference like "breakfast" or "the plumber thing" points at. */
object TaskMatcher {
    sealed interface Result {
        data class Single(val task: Task) : Result
        data class Ambiguous(val candidates: List<Task>) : Result
        data object None : Result
    }

    private val filler = setOf("the", "a", "an", "my", "task", "item", "thing", "to", "of", "for", "on")

    fun resolve(query: String, tasks: List<Task>, preferredMode: Mode? = null): Result {
        val ranked = tasks
            .map { it to score(query, it.title) + modeBias(it.mode, preferredMode) }
            .filter { it.second >= 0.5 }
            .sortedByDescending { it.second }
        if (ranked.isEmpty()) return Result.None
        val best = ranked.first().second
        val close = ranked.takeWhile { best - it.second < 0.12 }.map { it.first }
        return if (close.size == 1) Result.Single(close.single()) else Result.Ambiguous(close.take(5))
    }

    private fun modeBias(mode: Mode, preferred: Mode?): Double = when {
        mode == Mode.DONE -> -0.2
        mode == preferred -> 0.05
        else -> 0.0
    }

    /** Similarity in 0..1 between what was said and a task title. */
    fun score(query: String, title: String): Double {
        val q = words(query)
        val t = words(title)
        if (q.isEmpty() || t.isEmpty()) return 0.0
        val qs = q.joinToString(" ")
        val ts = t.joinToString(" ")
        if (qs == ts) return 1.0
        // Every spoken word should appear in the title; title words not mentioned cost a little.
        val coverage = q.sumOf { w -> t.maxOf { similarity(w, it) } } / q.size
        val precision = t.sumOf { w -> q.maxOf { similarity(w, it) } } / t.size
        val contains = if (ts.contains(qs)) 0.1 else 0.0
        return (0.75 * coverage + 0.25 * precision + contains).coerceAtMost(0.99)
    }

    private fun words(s: String): List<String> =
        Spoken.tokens(s).map { it.trimEnd('\'').removeSuffix("'s") }.filter { it !in filler }
            .ifEmpty { Spoken.tokens(s) }

    private fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val max = maxOf(a.length, b.length)
        val sim = 1.0 - levenshtein(a, b).toDouble() / max
        // Treat plural/singular and prefixes ("dish" vs "dishes") as near matches.
        val prefix = if (a.length >= 3 && b.length >= 3 && (a.startsWith(b) || b.startsWith(a))) 0.85 else 0.0
        return maxOf(sim, prefix)
    }

    private fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
