package com.jugglr.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.jugglr.app.data.Mode
import com.jugglr.app.voice.VoiceSession
import com.jugglr.app.voice.VoiceState
import com.jugglr.app.voice.describe
import com.jugglr.app.voice.minutesLabel

/** The voice interaction UI, used in the app's bottom sheet and the widget's capture dialog. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun VoicePanel(state: VoiceState, session: VoiceSession, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            VoiceState.Idle, VoiceState.Preparing -> {
                CircularProgressIndicator()
                Text("Preparing voice…")
            }
            is VoiceState.Listening -> {
                PulsingMic()
                Text(state.partial.ifBlank { if (state.stopping) "Finishing…" else "Listening…" }, style = MaterialTheme.typography.titleMedium)
                Text(
                    "“Now: make breakfast” · “Move breakfast to waiting” · “Start breakfast” · “Done breakfast”",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { session.edit(state.partial) }) {
                        Icon(Icons.Filled.Keyboard, null); Text(" Type")
                    }
                    Button(onClick = session::stopListening, enabled = !state.stopping) { Text("Done talking") }
                }
            }
            is VoiceState.Confirm -> {
                Text("“${state.heard}”", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(state.command.describe(), style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { state.secondsLeft / VoiceSession.CONFIRM_SECONDS.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onClose) { Text("Cancel") }
                    OutlinedButton(onClick = { session.edit(state.heard) }) { Text("Edit") }
                    Button(onClick = session::confirmNow) { Text("Do it") }
                }
            }
            is VoiceState.Editing -> {
                var text by remember(state) { mutableStateOf(state.text) }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    label = { Text("Command") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { session.submitText(text) }),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onClose) { Text("Cancel") }
                    OutlinedButton(onClick = session::listen) { Icon(Icons.Filled.Mic, null); Text(" Speak") }
                    Button(onClick = { session.submitText(text) }, enabled = text.isNotBlank()) { Text("Go") }
                }
            }
            is VoiceState.Choosing -> {
                Text("Which task?", style = MaterialTheme.typography.titleMedium)
                state.candidates.forEach { task ->
                    OutlinedButton(onClick = { session.choose(task) }, modifier = Modifier.fillMaxWidth()) {
                        Text(task.title + "  · " + task.mode.shortLabel +
                            (task.timeLimitMinutes?.let { " · " + minutesLabel(it) } ?: ""))
                    }
                }
                TextButton(onClick = onClose) { Text("Cancel") }
            }
            is VoiceState.Unrecognized -> {
                Text("“${state.heard}”", style = MaterialTheme.typography.titleMedium)
                Text("Not a command I know. Add it as a task?", color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mode.active.forEach { mode ->
                        Button(onClick = { session.addAs(state.heard, mode) }) { Text(mode.shortLabel) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onClose) { Text("Cancel") }
                    OutlinedButton(onClick = { session.edit(state.heard) }) { Text("Edit") }
                    OutlinedButton(onClick = session::listen) { Text("Try again") }
                }
            }
            is VoiceState.Result -> {
                Text(state.message, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.undo?.let { token -> OutlinedButton(onClick = { session.undo(token); onClose() }) { Text("Undo") } }
                    Button(onClick = onClose) { Text("OK") }
                }
            }
            is VoiceState.Error -> {
                Text(state.message, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onClose) { Text("Close") }
                    OutlinedButton(onClick = { session.edit("") }) { Text("Type") }
                    Button(onClick = session::listen) { Text("Try again") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PulsingMic() {
    val scale by rememberInfiniteTransition(label = "mic").animateFloat(
        initialValue = 0.9f, targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "scale",
    )
    Box(
        Modifier.size(72.dp).scale(scale).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Mic, "Listening", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(36.dp))
    }
}
