package com.jugglr.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.voice.minutesLabel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private val presetMinutes = listOf(5, 15, 30, 45, 60, 120)

/** Which date/time the pickers are setting. */
private enum class Picking { DUE, ALARM }

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TaskEditSheet(
    initial: Task,
    onSave: (Task) -> Unit,
    onDelete: (Task) -> Unit,
    onResetTimer: (Task) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    var mode by rememberSaveable { mutableStateOf(initial.mode) }
    var minutes by rememberSaveable { mutableStateOf(initial.timeLimitMinutes) }
    var customMinutes by rememberSaveable {
        mutableStateOf(initial.timeLimitMinutes?.takeIf { it !in presetMinutes }?.toString().orEmpty())
    }
    var dueAt by rememberSaveable { mutableStateOf(initial.dueAt) }
    var remind by rememberSaveable { mutableStateOf(initial.reminderAt != null) }
    var alarmAt by rememberSaveable { mutableStateOf(initial.alarmAt) }
    var pickingDate by remember { mutableStateOf<Picking?>(null) }
    var pickingTime by remember { mutableStateOf<Pair<Picking, LocalDate>?>(null) }
    val isNew = initial.id == 0L

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                .navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (isNew) "New task" else "Edit task", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("Title") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            // Chips wrap, so all five list names fit on a phone (a segmented row truncated them).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mode.active.forEach { m ->
                    FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.shortLabel) })
                }
            }

            Text("Time limit", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = minutes == null, onClick = { minutes = null; customMinutes = "" }, label = { Text("None") })
                presetMinutes.forEach { p ->
                    FilterChip(selected = minutes == p, onClick = { minutes = p; customMinutes = "" }, label = { Text(minutesLabel(p)) })
                }
            }
            OutlinedTextField(
                value = customMinutes,
                onValueChange = { v ->
                    customMinutes = v.filter(Char::isDigit).take(4)
                    customMinutes.toIntOrNull()?.takeIf { it > 0 }?.let { minutes = it }
                },
                label = { Text("Custom minutes") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            if (mode == Mode.NOW && (minutes ?: 0) > 60) {
                Text("Now is for things under an hour — consider Someday.", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (mode == Mode.CALENDAR) "When" else "Due", style = MaterialTheme.typography.labelLarge)
                    Text(dueAt?.let { formatWhen(it) } ?: if (mode == Mode.CALENDAR) "No date" else "No due date", style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = { pickingDate = Picking.DUE }) { Text(if (dueAt == null) "Set" else "Change") }
                if (dueAt != null) TextButton(onClick = { dueAt = null; remind = false }) { Text("Clear") }
            }
            if (dueAt != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Remind me at the due time", Modifier.weight(1f))
                    Switch(checked = remind, onCheckedChange = { remind = it })
                }
            }

            // Waiting On is for tasks blocked on someone else; dated events with alarms go in Calendar.
            if (mode == Mode.WAITING) {
                Text(
                    if (alarmAt != null) "Waiting tasks don't ring: the alarm is removed when you save. Use Calendar for events."
                    else "Need an alarm? Put dated events in Calendar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (alarmAt != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Alarm", style = MaterialTheme.typography.labelLarge)
                    Text(alarmAt?.let { formatWhen(it) } ?: "No alarm", style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = { pickingDate = Picking.ALARM }) { Text(if (alarmAt == null) "Set" else "Change") }
                if (alarmAt != null) TextButton(onClick = { alarmAt = null }) { Text("Clear") }
            }
            alarmAt?.takeIf { mode != Mode.WAITING && it <= System.currentTimeMillis() }?.let {
                Text("That time has passed, so the alarm won't ring.", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = notes, onValueChange = { notes = it }, label = { Text("Notes") },
                modifier = Modifier.fillMaxWidth(), minLines = 3,
            )

            if (!isNew && initial.spentMs(System.currentTimeMillis()) > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Time spent: ${formatClock(initial.spentMs(System.currentTimeMillis()))}", Modifier.weight(1f))
                    TextButton(onClick = { onResetTimer(initial) }) { Text("Reset timer") }
                }
            }

            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isNew) {
                    TextButton(onClick = { onDelete(initial) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = title.isNotBlank(),
                    onClick = {
                        onSave(
                            initial.copy(
                                title = title.trim(), notes = notes.trim(), mode = mode,
                                timeLimitMinutes = minutes, dueAt = dueAt,
                                reminderAt = if (remind) dueAt else null,
                                alarmAt = alarmAt.takeIf { mode != Mode.WAITING },
                            ),
                        )
                    },
                ) { Text("Save") }
            }
        }
    }

    pickingDate?.let { target ->
        val zone = ZoneId.systemDefault()
        val current = if (target == Picking.DUE) dueAt else alarmAt
        // DatePicker works in UTC midnight millis.
        val initialDate = current?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: LocalDate.now()
        val state = rememberDatePickerState(initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = null },
            confirmButton = {
                TextButton(onClick = {
                    pickingDate = null
                    pickingTime = state.selectedDateMillis?.let { target to Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                }) { Text("Next") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = null }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }

    pickingTime?.let { (target, date) ->
        val zone = ZoneId.systemDefault()
        val current = (if (target == Picking.DUE) dueAt else alarmAt)
            ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: LocalTime.of(9, 0)
        val state = rememberTimePickerState(current.hour, current.minute)
        AlertDialog(
            onDismissRequest = { pickingTime = null },
            confirmButton = {
                TextButton(onClick = {
                    val at = date.atTime(state.hour, state.minute).atZone(zone).toInstant().toEpochMilli()
                    if (target == Picking.DUE) {
                        // A Calendar event rings at its time unless an alarm is already set.
                        if (mode == Mode.CALENDAR && alarmAt == null) alarmAt = at
                        dueAt = at
                    } else {
                        alarmAt = at
                    }
                    pickingTime = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingTime = null }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
    }
}

@Composable
fun SettingsDialog(recipient: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(recipient) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Default recipient for emailed lists (optional).")
                OutlinedTextField(
                    value = value, onValueChange = { value = it }, singleLine = true,
                    label = { Text("Email address") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(value) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
