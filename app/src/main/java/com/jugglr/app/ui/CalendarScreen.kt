package com.jugglr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jugglr.app.calendar.CalendarAgenda
import com.jugglr.app.data.Task
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * The Calendar tab: the next three events as text, a month grid with a dot on days that have
 * events, a quick-add card (title, notes, time, alarm) for the selected day, and that day's events.
 */
@Composable
fun CalendarScreen(tasks: List<Task>, actions: ListActions) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val today = LocalDate.now(zone)
    // Saved as epoch days so the selection survives rotation.
    var selectedDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedDay)
    var monthOffset by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(today).plusMonths(monthOffset.toLong())

    val upcoming = remember(tasks, now / 60_000) { CalendarAgenda.upcoming(tasks, now) }
    val byDay = remember(tasks) { CalendarAgenda.byDay(tasks, zone) }
    val undated = remember(tasks) { CalendarAgenda.undated(tasks) }
    val dayEvents = byDay[selected].orEmpty()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 180.dp)) {
        item { Upcoming(upcoming, now, actions) }
        item {
            MonthGrid(
                month = month,
                today = today,
                selected = selected,
                hasEvents = { it in byDay },
                onMonth = { monthOffset += it },
                onSelect = { selectedDay = it.toEpochDay() },
            )
        }
        item { QuickAdd(selected, zone, actions) }
        item {
            SectionLabel(selected.format(DateTimeFormatter.ofPattern("EEEE, MMMM d")) +
                if (dayEvents.isEmpty()) " · nothing scheduled" else "")
        }
        items(dayEvents, key = { it.id }) { task ->
            TaskRow(task, actions, dragging = false, handle = null)
            HorizontalDivider()
        }
        if (undated.isNotEmpty()) {
            item { SectionLabel("No date") }
            items(undated, key = { it.id }) { task ->
                TaskRow(task, actions, dragging = false, handle = null)
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

private val upcomingFormat = DateTimeFormatter.ofPattern("EEE MMM d · h:mm a")

/** The next three events as plain text lines; tap one to edit it. */
@Composable
private fun Upcoming(events: List<Task>, now: Long, actions: ListActions) {
    val zone = ZoneId.systemDefault()
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Next up", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (events.isEmpty()) {
                Text("Nothing coming up", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            events.forEach { task ->
                Row(
                    Modifier.fillMaxWidth().clickable { actions.edit(task) }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        Instant.ofEpochMilli(task.dueAt!!).atZone(zone).format(upcomingFormat),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "  ${task.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if ((task.alarmAt ?: 0) > now) {
                        Icon(Icons.Filled.Alarm, "Alarm set", Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    hasEvents: (LocalDate) -> Boolean,
    onMonth: (Int) -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val firstDow = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val weekdays = (0..6).map { firstDow.plus(it.toLong()) }
    val lead = (month.atDay(1).dayOfWeek.value - firstDow.value + 7) % 7
    val cells: List<LocalDate?> = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonth(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clickable { onSelect(today); onMonth(-monthsBetween(today, month)) },
            )
            IconButton(onClick = { onMonth(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
        }
        Row(Modifier.fillMaxWidth()) {
            weekdays.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                (0 until 7).forEach { i ->
                    val day = week.getOrNull(i)
                    Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                        if (day != null) DayCell(day, day == today, day == selected, hasEvents(day)) { onSelect(day) }
                    }
                }
            }
        }
    }
}

/** Months from [month] back to today's month: the offset change that returns to today. */
private fun monthsBetween(today: LocalDate, month: YearMonth): Int =
    (month.year - today.year) * 12 + (month.monthValue - today.monthValue)

@Composable
private fun DayCell(day: LocalDate, isToday: Boolean, isSelected: Boolean, hasEvents: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.size(40.dp)
            .then(if (isSelected) Modifier.background(colors.primary, CircleShape) else Modifier)
            .then(if (isToday && !isSelected) Modifier.border(BorderStroke(1.dp, colors.primary), CircleShape) else Modifier)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "${day.dayOfMonth}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (isSelected) colors.onPrimary else colors.onSurface,
            fontWeight = if (isToday) FontWeight.Bold else null,
        )
        Box(
            Modifier.size(5.dp).then(
                if (hasEvents) Modifier.background(if (isSelected) colors.onPrimary else colors.tertiary, CircleShape)
                else Modifier,
            ),
        )
    }
}

/** Small card to add an event on [day]: title, notes, time and an alarm switch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAdd(day: LocalDate, zone: ZoneId, actions: ListActions) {
    var title by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var minuteOfDay by rememberSaveable { mutableIntStateOf(9 * 60) }
    var alarm by rememberSaveable { mutableStateOf(true) }
    var pickingTime by remember { mutableStateOf(false) }
    val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    val at = day.atTime(time).atZone(zone).toInstant().toEpochMilli()

    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Add sits up here: the floating buttons cover the card's bottom-right corner.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Add to ${day.format(DateTimeFormatter.ofPattern("EEE MMM d"))}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = title.isNotBlank(),
                    onClick = {
                        actions.addCalendar(title.trim(), notes, at, alarm)
                        title = ""
                        notes = ""
                    },
                ) { Text("Add") }
            }
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("Event") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = notes, onValueChange = { notes = it }, label = { Text("Notes") },
                minLines = 1, maxLines = 3, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { pickingTime = true }) {
                    Text(time.format(DateTimeFormatter.ofPattern("h:mm a")))
                }
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.Alarm, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(" Alarm", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(4.dp))
                Switch(checked = alarm, onCheckedChange = { alarm = it })
            }
            if (alarm && at <= System.currentTimeMillis()) {
                Text("That time has passed, so the alarm won't ring.", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(2.dp))
        }
    }

    if (pickingTime) {
        val state = rememberTimePickerState(time.hour, time.minute)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            confirmButton = {
                TextButton(onClick = { minuteOfDay = state.hour * 60 + state.minute; pickingTime = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
    }
}
