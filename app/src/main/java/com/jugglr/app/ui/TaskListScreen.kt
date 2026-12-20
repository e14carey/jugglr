package com.jugglr.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material3.Badge
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.mail.Suggestion
import com.jugglr.app.voice.minutesLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Callbacks from the list screen; implemented by MainActivity on top of the ViewModel. */
interface ListActions {
    fun selectTab(mode: Mode)
    fun edit(task: Task)
    fun newTask()
    fun openVoice()
    fun export()
    fun openSettings()
    fun move(task: Task, mode: Mode)
    fun addCalendar(title: String, notes: String, at: Long, alarm: Boolean)
    fun toggleDone(task: Task)
    fun toggleTimer(task: Task)
    fun toEdge(task: Task, top: Boolean)
    fun reorder(ids: List<Long>)
    fun delete(task: Task)
    fun clearDone()
    fun addSuggestion(s: Suggestion)
    fun dismissSuggestion(s: Suggestion)
    fun openInGmail(s: Suggestion)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskListScreen(
    tab: Mode,
    tasks: Map<Mode, List<Task>>,
    suggestions: List<Suggestion>,
    snackbar: SnackbarHostState,
    actions: ListActions,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Jugglr") },
                actions = {
                    IconButton(onClick = actions::export) { Icon(Icons.Filled.Email, "Export lists by email") }
                    IconButton(onClick = actions::openSettings) { Icon(Icons.Filled.Settings, "Settings") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FloatingActionButton(
                    onClick = actions::newTask,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ) { Icon(Icons.Filled.Add, "Add task") }
                LargeFloatingActionButton(onClick = actions::openVoice) { Icon(Icons.Filled.Mic, "Voice command") }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryScrollableTabRow(selectedTabIndex = Mode.entries.indexOf(tab), edgePadding = 0.dp) {
                Mode.entries.forEach { mode ->
                    val count = tasks[mode].orEmpty().size
                    Tab(
                        selected = mode == tab,
                        onClick = { actions.selectTab(mode) },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(mode.shortLabel, maxLines = 1)
                                if (count > 0 && mode != Mode.DONE) {
                                    Spacer(Modifier.width(4.dp))
                                    Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) { Text("$count") }
                                }
                            }
                        },
                    )
                }
            }
            if (tab == Mode.INBOX) {
                MailStrip(suggestions, actions::addSuggestion, actions::dismissSuggestion, actions::openInGmail)
            }
            if (tab == Mode.CALENDAR) {
                CalendarScreen(tasks[Mode.CALENDAR].orEmpty(), actions)
            } else {
                TaskList(tab, tasks[tab].orEmpty(), actions)
            }
        }
    }
}

@Composable
private fun TaskList(mode: Mode, tasks: List<Task>, actions: ListActions) {
    if (tasks.isEmpty()) {
        EmptyState(mode)
        return
    }
    // Local copy so drag-and-drop feels instant; persisted when the drag ends.
    var items by remember(tasks) { mutableStateOf(tasks) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        items = items.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 180.dp),
    ) {
        items(items, key = { it.id }) { task ->
            ReorderableItem(reorderState, key = task.id, enabled = mode != Mode.DONE) { dragging ->
                val handle = Modifier.draggableHandle(onDragStopped = { actions.reorder(items.map { it.id }) })
                SwipeRow(task, actions) {
                    TaskRow(task, actions, dragging, if (mode != Mode.DONE) handle else null)
                }
                HorizontalDivider()
            }
        }
        if (mode == Mode.DONE) {
            item {
                TextButton(onClick = actions::clearDone, modifier = Modifier.padding(16.dp)) { Text("Clear done tasks") }
            }
        }
    }
}

private fun Mode.previous(): Mode? = when (this) {
    Mode.NOW -> Mode.INBOX
    Mode.WAITING -> Mode.NOW
    Mode.SOMEDAY -> Mode.WAITING
    else -> null
}

private fun Mode.next(): Mode? = when (this) {
    Mode.INBOX -> Mode.NOW
    Mode.NOW -> Mode.WAITING
    Mode.WAITING -> Mode.SOMEDAY
    else -> null
}

/** Swiping a row moves it to the neighbouring list: right -> the tab to the left, and vice versa. */
@Composable
private fun SwipeRow(task: Task, actions: ListActions, content: @Composable () -> Unit) {
    val left = if (task.mode == Mode.DONE) task.previousMode ?: Mode.NOW else task.mode.previous()
    val right = task.mode.next()
    val offset = remember(task.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableStateOf(1) }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width }) {
        val dx = offset.value
        if (dx != 0f) {
            val toStart = dx > 0 // finger moved right: reveal the list to the left
            val target = if (toStart) left else right
            Row(
                Modifier.matchParentSize().background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (toStart) Arrangement.Start else Arrangement.End,
            ) {
                if (toStart) Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                Text(" ${target?.label.orEmpty()} ", color = MaterialTheme.colorScheme.onTertiaryContainer)
                if (!toStart) Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(task.id, left, right) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val dx = offset.value
                            val target = when {
                                dx > width * 0.35f -> left
                                dx < -width * 0.35f -> right
                                else -> null
                            }
                            scope.launch {
                                if (target != null) {
                                    offset.animateTo(if (dx > 0) width.toFloat() else -width.toFloat())
                                    actions.move(task, target)
                                }
                                offset.animateTo(0f)
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { change, amount ->
                        val next = offset.value + amount
                        // Only allow swiping towards a list that exists.
                        val allowed = (next > 0 && left != null) || (next < 0 && right != null) || next == 0f
                        if (allowed) {
                            change.consume()
                            scope.launch { offset.snapTo(next) }
                        }
                    }
                },
        ) { content() }
    }
}

@OptIn(ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun TaskRow(task: Task, actions: ListActions, dragging: Boolean, handle: Modifier?) {
    val now by produceState(System.currentTimeMillis(), task.isRunning, task.totalSpentMs) {
        value = System.currentTimeMillis()
        while (task.isRunning) {
            delay(1_000)
            value = System.currentTimeMillis()
        }
    }
    val done = task.mode == Mode.DONE
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(if (dragging) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)
            .clickable { actions.edit(task) }
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = done, onCheckedChange = { actions.toggleDone(task) })
        Column(Modifier.weight(1f)) {
            Text(
                task.title,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                // Tasks from mail are titled with the whole email summary (up to 240 characters): show all of it.
                maxLines = if (task.sourceRef != null) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
            val chips = rowChips(task, now)
            if (chips.isNotEmpty() || task.notes.isNotBlank()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
                    chips.forEach { (text, warn) ->
                        Text(
                            text,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (task.notes.isNotBlank()) {
                        Icon(Icons.AutoMirrored.Outlined.Notes, "Has notes", Modifier.height(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (task.mode == Mode.NOW && (task.timeLimitMinutes ?: 0) > 60) {
                SuggestionChip(
                    onClick = { actions.move(task, Mode.SOMEDAY) },
                    label = { Text("Over an hour — move to Someday?") },
                )
            }
        }
        if (!done) {
            TimerButton(task, now) { actions.toggleTimer(task) }
        }
        RowMenu(task, actions)
        if (handle != null) {
            Icon(Icons.Filled.DragHandle, "Reorder", handle.padding(8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun rowChips(task: Task, now: Long): List<Pair<String, Boolean>> = buildList {
    if (!task.isRunning) task.timeLimitMinutes?.let { add(minutesLabel(it) to false) }
    val spent = task.spentMs(now)
    if (!task.isRunning && spent >= 60_000) add("${spent / 60_000} min spent" to false)
    if (task.mode == Mode.CALENDAR) {
        // The event time; a past event isn't overdue.
        task.dueAt?.let { add(formatWhen(it, now) to false) }
    } else {
        task.dueAt?.let { add("due ${formatWhen(it, now)}" to (it < now && task.mode != Mode.DONE)) }
    }
    task.alarmAt?.takeIf { it > now && task.mode != Mode.DONE }?.let { add("alarm ${formatWhen(it, now)}" to false) }
    if (task.mode == Mode.WAITING) task.waitingSince?.let { add("waiting ${formatAge(it, now)}" to false) }
    if (task.mode == Mode.DONE) task.completedAt?.let { add("done ${formatWhen(it, now)}" to false) }
}

@Composable
private fun TimerButton(task: Task, now: Long, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (task.isRunning) {
            val remaining = task.remainingMs(now)
            Text(
                formatClock(remaining ?: task.spentMs(now)),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = if (remaining != null && remaining < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
        IconButton(onClick = onClick) {
            if (task.isRunning) Icon(Icons.Filled.Pause, "Pause timer")
            else Icon(Icons.Filled.PlayArrow, "Start timer")
        }
    }
}

@Composable
private fun RowMenu(task: Task, actions: ListActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, "More") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Mode.entries.filter { it != task.mode }.forEach { mode ->
                DropdownMenuItem(text = { Text("Move to ${mode.label}") }, onClick = { open = false; actions.move(task, mode) })
            }
            if (task.mode != Mode.DONE) {
                DropdownMenuItem(text = { Text("Move to top") }, onClick = { open = false; actions.toEdge(task, true) })
                DropdownMenuItem(text = { Text("Move to bottom") }, onClick = { open = false; actions.toEdge(task, false) })
            }
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                onClick = { open = false; actions.delete(task) },
            )
        }
    }
}

@Composable
private fun EmptyState(mode: Mode) {
    val (title, hint) = when (mode) {
        Mode.INBOX -> "Inbox is empty" to "New tasks land here until you sort them.\nTry the mic: “Add call the dentist”"
        Mode.NOW -> "Nothing to do right now" to "Things that take under an hour.\nTry the mic: “Now: make breakfast for twenty minutes”"
        Mode.WAITING -> "Not waiting on anything" to "Tasks waiting for someone else to act.\nTry: “Waiting on the plumber's quote”"
        Mode.SOMEDAY -> "No someday projects" to "Longer-term projects and ideas.\nTry: “Someday learn to juggle”"
        Mode.CALENDAR -> "No events" to "Dated events with alarms.\nTry: “Calendar dentist at three pm tomorrow”"
        Mode.DONE -> "Nothing done yet" to "Checked-off tasks land here, with the time you spent."
    }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
