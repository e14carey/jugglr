package com.jugglr.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import com.jugglr.app.mail.Suggestion
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.export.EmailExporter
import com.jugglr.app.ui.JugglrTheme
import com.jugglr.app.ui.ListActions
import com.jugglr.app.ui.SettingsDialog
import com.jugglr.app.ui.TaskEditSheet
import com.jugglr.app.ui.TaskListScreen
import com.jugglr.app.ui.VoicePanel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: TaskViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            viewModel.exportRequests.collect { export() }
        }
        setContent { JugglrTheme { JugglrApp(viewModel) } }
    }

    private suspend fun export() {
        EmailExporter.send(this, graph.repository.all(), viewModel.exportRecipient)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JugglrApp(viewModel: TaskViewModel) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val voiceState by viewModel.voice.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.openVoice()
        else viewModel.voice.edit("") // No mic: still allow typed commands.
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun askForNotifications() {
        if (!granted(Manifest.permission.POST_NOTIFICATIONS)) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message.text,
                actionLabel = if (message.undo != null) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undo?.let(viewModel::undo)
        }
    }

    BackHandler(enabled = state.tab != Mode.NOW) { viewModel.selectTab(Mode.NOW) }

    TaskListScreen(
        tab = state.tab,
        tasks = state.tasks,
        suggestions = state.suggestions,
        snackbar = snackbar,
        actions = object : ListActions {
            override fun selectTab(mode: Mode) = viewModel.selectTab(mode)
            override fun edit(task: Task) = viewModel.edit(task)
            override fun newTask() = viewModel.newTask()
            override fun openVoice() {
                if (granted(Manifest.permission.RECORD_AUDIO)) viewModel.openVoice()
                else micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
            override fun export() = viewModel.requestExport()
            override fun openSettings() = viewModel.openSettings(true)
            override fun move(task: Task, mode: Mode) = viewModel.move(task, mode)
            override fun addCalendar(title: String, notes: String, at: Long, alarm: Boolean) {
                if (alarm) askForNotifications()
                viewModel.addCalendar(title, notes, at, alarm)
            }
            override fun toggleDone(task: Task) = viewModel.toggleDone(task)
            override fun toggleTimer(task: Task) {
                if (!task.isRunning) askForNotifications()
                viewModel.toggleTimer(task)
            }
            override fun toEdge(task: Task, top: Boolean) = viewModel.toEdge(task, top)
            override fun reorder(ids: List<Long>) = viewModel.reorder(ids)
            override fun delete(task: Task) = viewModel.delete(task)
            override fun clearDone() = viewModel.clearDone()
            override fun addSuggestion(s: Suggestion) = viewModel.addSuggestion(s)
            override fun dismissSuggestion(s: Suggestion) = viewModel.dismissSuggestion(s)
            override fun openInGmail(s: Suggestion) {
                // Hands the link to the Gmail app or a browser; Jugglr has no network access itself.
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.gmailUrl)))
                } catch (_: ActivityNotFoundException) {
                }
            }
        },
    )

    state.editing?.let { task ->
        TaskEditSheet(
            initial = task,
            onSave = {
                if (it.reminderAt != null || it.alarmAt != null) askForNotifications()
                viewModel.save(it)
            },
            onDelete = viewModel::delete,
            onResetTimer = { viewModel.resetTimer(it); viewModel.closeEditor() },
            onDismiss = viewModel::closeEditor,
        )
    }

    if (state.voiceOpen || voiceState is com.jugglr.app.voice.VoiceState.Editing) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeVoice,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            VoicePanel(voiceState, viewModel.voice, onClose = viewModel::closeVoice)
        }
    }

    if (state.settingsOpen) {
        SettingsDialog(
            recipient = viewModel.exportRecipient,
            onSave = { viewModel.exportRecipient = it; viewModel.openSettings(false) },
            onDismiss = { viewModel.openSettings(false) },
        )
    }
}
