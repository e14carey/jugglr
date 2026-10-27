package com.jugglr.app.alarm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.jugglr.app.ui.JugglrTheme
import com.jugglr.app.ui.formatWhen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Full-screen alarm shown over the lock screen while [AlarmService] rings. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        // Close once the alarm stops, whether from here, the notification or the timeout.
        lifecycleScope.launch {
            AlarmService.ringing.first { it == null }
            finish()
        }
        setContent {
            JugglrTheme {
                val alarm by AlarmService.ringing.collectAsStateWithLifecycle()
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    alarm?.let { ringing ->
                        Column(
                            Modifier.fillMaxSize().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Filled.Alarm, null, Modifier.height(72.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(24.dp))
                            Text(ringing.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                            Text(formatWhen(ringing.at), style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(48.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                FilledTonalButton(
                                    onClick = { AlarmService.dismiss(this@AlarmActivity, ringing.taskId, snooze = true) },
                                    modifier = Modifier.weight(1f).height(64.dp),
                                ) { Text("Snooze ${AlarmService.SNOOZE_MS / 60_000} min") }
                                Button(
                                    onClick = { AlarmService.dismiss(this@AlarmActivity, ringing.taskId, snooze = false) },
                                    modifier = Modifier.weight(1f).height(64.dp),
                                ) { Text("Dismiss") }
                            }
                        }
                    }
                }
            }
        }
    }
}
