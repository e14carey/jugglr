package com.jugglr.app.voice

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Helpers for the spoken forms Vosk produces: lowercase words, no punctuation, numbers spelled
 * out ("twenty five minutes"). Digits are accepted too so typed commands work the same way.
 */
object Spoken {
    private val units = mapOf(
        "zero" to 0, "oh" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11,
        "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
    )
    private val tens = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
    )

    fun normalize(text: String): String =
        text.lowercase()
            .replace(Regex("(\\d)\\s*:\\s*(\\d)"), "$1:$2")
            .replace(Regex("[^a-z0-9:'\\s]"), " ")
            .replace(Regex("(?<!\\d):|:(?!\\d)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun tokens(text: String): List<String> = normalize(text).split(" ").filter { it.isNotEmpty() }

    /** Parses a number starting at [start]; returns the value and how many tokens it used. */
    fun number(tokens: List<String>, start: Int): Pair<Int, Int>? {
        val first = tokens.getOrNull(start) ?: return null
        first.toIntOrNull()?.let { return it to 1 }
        if (first == "a" || first == "an") return 1 to 1
        var value: Int
        var used: Int
        when {
            first in units -> { value = units.getValue(first); used = 1 }
            first in tens -> {
                value = tens.getValue(first); used = 1
                units[tokens.getOrNull(start + 1)]?.takeIf { it in 1..9 }?.let { value += it; used++ }
            }
            else -> return null
        }
        if (tokens.getOrNull(start + used) == "hundred") {
            value *= 100; used++
            if (tokens.getOrNull(start + used) == "and") used++
            number(tokens, start + used)?.takeIf { it.first < 100 }?.let { (rest, n) ->
                value += rest; used += n
            }
        }
        return value to used
    }

    /** Parses a whole token list as a duration in minutes ("an hour and a half" -> 90). */
    fun duration(tokens: List<String>): Int? {
        if (tokens.isEmpty()) return null
        val t = tokens.filterNot { it == "for" }.joinToString(" ")
        when (t) {
            "half an hour", "half hour", "a half hour" -> return 30
            "quarter of an hour", "a quarter of an hour", "quarter hour", "a quarter hour" -> return 15
        }
        val words = t.split(" ")
        var i = 0
        var total = 0.0
        var sawUnit = false
        while (i < words.size) {
            if (words[i] == "and") { i++; continue }
            val (n, used) = number(words, i) ?: return null
            i += used
            var value = n.toDouble()
            if (words.getOrNull(i) == "and" && words.getOrNull(i + 1) == "a" && words.getOrNull(i + 2) == "half") {
                value += 0.5; i += 3
            }
            val unit = words.getOrNull(i) ?: return null
            val minutes = when (unit) {
                "hour", "hours", "hr", "hrs" -> value * 60
                "minute", "minutes", "min", "mins" -> value
                else -> return null
            }
            i++
            total += minutes
            sawUnit = true
            if (words.getOrNull(i) == "and" && words.getOrNull(i + 1) == "a" && words.getOrNull(i + 2) == "half") {
                total += if (unit.startsWith("h")) 30.0 else 0.5
                i += 3
            }
        }
        return if (sawUnit && total > 0) Math.round(total).toInt() else null
    }

    /**
     * Splits a trailing duration off a phrase: "make breakfast for twenty minutes" ->
     * ("make breakfast", 20). Returns the original tokens and null when there is none.
     */
    fun trailingDuration(tokens: List<String>): Pair<List<String>, Int?> {
        for (k in 1 until tokens.size) {
            if (tokens[k] !in setOf("for", "takes", "taking", "about")) continue
            duration(tokens.subList(k + 1, tokens.size))?.let { return tokens.subList(0, k) to it }
        }
        return tokens to null
    }

    private val weekdays = mapOf(
        "monday" to DayOfWeek.MONDAY, "tuesday" to DayOfWeek.TUESDAY,
        "wednesday" to DayOfWeek.WEDNESDAY, "thursday" to DayOfWeek.THURSDAY,
        "friday" to DayOfWeek.FRIDAY, "saturday" to DayOfWeek.SATURDAY, "sunday" to DayOfWeek.SUNDAY,
    )

    /**
     * Splits the longest trailing time expression off a phrase:
     * "call mom at five pm tomorrow" -> ("call mom", tomorrow 17:00).
     */
    fun trailingWhen(tokens: List<String>, now: ZonedDateTime): Pair<List<String>, ZonedDateTime>? {
        for (k in 1 until tokens.size) {
            whenOf(tokens.subList(k, tokens.size), now)?.let { return tokens.subList(0, k) to it }
        }
        return null
    }

    /** Parses a complete time expression, or returns null if any token is not understood. */
    fun whenOf(tokens: List<String>, now: ZonedDateTime): ZonedDateTime? {
        var day: ZonedDateTime? = null
        var time: LocalTime? = null
        var explicitAmPm = false
        var i = 0
        while (i < tokens.size) {
            val w = tokens[i]
            when {
                w in setOf("on", "this", "the") -> i++
                w == "today" -> { day = now; i++ }
                w == "tonight" -> { day = now; if (time == null) time = LocalTime.of(20, 0); i++ }
                w == "tomorrow" -> { day = now.plusDays(1); i++ }
                w == "next" && tokens.getOrNull(i + 1) in weekdays -> {
                    day = now.with(TemporalAdjusters.next(weekdays.getValue(tokens[i + 1]))); i += 2
                }
                w in weekdays -> {
                    day = now.with(TemporalAdjusters.next(weekdays.getValue(w))); i++
                }
                w == "morning" -> { if (time == null) time = LocalTime.of(9, 0); i++ }
                w == "afternoon" -> { if (time == null) time = LocalTime.of(14, 0); i++ }
                w == "evening" -> { if (time == null) time = LocalTime.of(18, 0); i++ }
                w == "noon" || w == "midday" -> { time = LocalTime.NOON; explicitAmPm = true; i++ }
                w == "midnight" -> { time = LocalTime.MIDNIGHT; explicitAmPm = true; i++ }
                w == "in" -> {
                    val minutes = duration(tokens.subList(i + 1, tokens.size)) ?: return null
                    if (day != null || time != null) return null
                    return now.plusMinutes(minutes.toLong()).truncatedTo(ChronoUnit.MINUTES)
                }
                w == "at" || w == "by" -> {
                    val next = tokens.getOrNull(i + 1)
                    if (next == "noon" || next == "midnight" || next == "midday") { i++; continue }
                    val (t, ampm, used) = clock(tokens, i + 1) ?: return null
                    time = t; explicitAmPm = ampm; i += 1 + used
                }
                else -> {
                    // A bare time is only accepted when it is unambiguous ("five pm", "5:30").
                    val (t, ampm, used) = clock(tokens, i) ?: return null
                    if (!ampm && !w.contains(':')) return null
                    time = t; explicitAmPm = ampm; i += used
                }
            }
        }
        if (day == null && time == null) return null
        val base = (day ?: now).truncatedTo(ChronoUnit.DAYS)
        val chosenTime = time ?: LocalTime.of(9, 0)
        var result = base.with(chosenTime)
        if (day == null) {
            // Time only: pick the next time it occurs, trying pm for an ambiguous hour first.
            val candidates = buildList {
                add(result)
                if (!explicitAmPm && chosenTime.hour < 12) add(result.plusHours(12))
                add(result.plusDays(1))
            }
            result = candidates.first { it.isAfter(now) }
        } else if (!explicitAmPm && time != null && chosenTime.hour in 1..6) {
            // "tomorrow at five" almost always means 5pm.
            result = result.plusHours(12)
        }
        return result
    }

    /** Parses a clock time at [start]: returns time, whether am/pm was explicit, tokens used. */
    private fun clock(tokens: List<String>, start: Int): Triple<LocalTime, Boolean, Int>? {
        val first = tokens.getOrNull(start) ?: return null
        var used: Int
        var hour: Int
        var minute = 0
        var ampm: String? = null
        val digits = Regex("^(\\d{1,2})(?::(\\d{2}))?(am|pm)?$").matchEntire(first)
        if (digits != null) {
            hour = digits.groupValues[1].toInt()
            minute = digits.groupValues[2].ifEmpty { "0" }.toInt()
            ampm = digits.groupValues[3].ifEmpty { null }
            used = 1
        } else {
            if (first == "a" || first == "an") return null
            val (h, n) = number(tokens, start) ?: return null
            hour = h
            used = n
            if (tokens.getOrNull(start + used) == "oh") {
                val (m, k) = number(tokens, start + used + 1)?.takeIf { it.first < 10 } ?: return null
                minute = m
                used += 1 + k
            } else if (tokens.getOrNull(start + used) !in setOf("a", "an")) {
                val mins = number(tokens, start + used)
                if (mins != null && mins.first in 0..59) {
                    minute = mins.first
                    used += mins.second
                }
            }
        }
        when (tokens.getOrNull(start + used)) {
            "am", "pm" -> { ampm = tokens[start + used]; used++ }
            "a", "p" -> if (tokens.getOrNull(start + used + 1) == "m") {
                ampm = tokens[start + used] + "m"; used += 2
            }
            "o'clock", "oclock" -> used++
            "o" -> if (tokens.getOrNull(start + used + 1) == "clock") used += 2
        }
        if (minute !in 0..59) return null
        when (ampm) {
            "am" -> { if (hour !in 1..12) return null; if (hour == 12) hour = 0 }
            "pm" -> { if (hour !in 1..12) return null; if (hour != 12) hour += 12 }
            else -> if (hour !in 0..23) return null
        }
        return Triple(LocalTime.of(hour, minute), ampm != null || hour >= 13 || hour == 0, used)
    }
}
