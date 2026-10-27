package com.jugglr.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.jugglr.app.data.Mode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
fun JugglrTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = colors, content = content)
}

val Mode.shortLabel: String
    get() = when (this) {
        Mode.WAITING -> "Waiting"
        else -> label
    }

fun formatClock(ms: Long): String {
    val total = kotlin.math.abs(ms) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val body = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    return if (ms < 0) "+$body" else body
}

fun formatWhen(ms: Long, now: Long = System.currentTimeMillis()): String {
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(ms).atZone(zone)
    val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), at.toLocalDate())
    val time = at.format(DateTimeFormatter.ofPattern("h:mm a"))
    return when (days) {
        0L -> "today $time"
        1L -> "tomorrow $time"
        -1L -> "yesterday $time"
        in 2..6 -> at.format(DateTimeFormatter.ofPattern("EEE")) + " $time"
        else -> at.format(DateTimeFormatter.ofPattern("MMM d")) + " $time"
    }
}

fun formatAge(since: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (now - since) / 60_000
    return when {
        minutes < 60 -> "${minutes}m"
        minutes < 60 * 24 -> "${minutes / 60}h"
        else -> "${minutes / (60 * 24)}d"
    }
}
