package com.jugglr.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jugglr.app.mail.Suggestion

/**
 * "From mail (N)" above the Inbox: important email llmr summarised on the phone. Add turns one into an
 * Inbox task, Dismiss hides it for good; tapping a row shows the whole summary.
 */
@Composable
fun MailStrip(
    suggestions: List<Suggestion>,
    onAdd: (Suggestion) -> Unit,
    onDismiss: (Suggestion) -> Unit,
    onOpen: (Suggestion) -> Unit,
) {
    if (suggestions.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(true) }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.MarkEmailUnread, null)
            Spacer(Modifier.width(8.dp))
            Text("From mail (${suggestions.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Collapse" else "Expand")
        }
        AnimatedVisibility(open) {
            // Capped so a long list never pushes the Inbox off screen.
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                suggestions.forEachIndexed { i, s ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SuggestionRow(s, onAdd, onDismiss, onOpen)
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(s: Suggestion, onAdd: (Suggestion) -> Unit, onDismiss: (Suggestion) -> Unit, onOpen: (Suggestion) -> Unit) {
    var expanded by rememberSaveable(s.messageId) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(start = 16.dp, end = 8.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                s.sender,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (s.priority == 1) {
                Text("urgent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }
        Text(
            s.summary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
        val todo = listOfNotNull(s.action, s.due?.let { "due $it" }).joinToString(" · ")
        if (todo.isNotEmpty()) {
            Text(todo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onOpen(s) }) { Text("Open in Gmail") }
            TextButton(onClick = { onDismiss(s) }) { Text("Dismiss") }
            FilledTonalButton(onClick = { onAdd(s) }) { Text("Add") }
        }
    }
}
