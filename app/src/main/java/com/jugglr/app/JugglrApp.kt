package com.jugglr.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import com.jugglr.app.alarm.AlarmScheduler
import com.jugglr.app.data.JugglrDb
import com.jugglr.app.data.Task
import com.jugglr.app.data.TaskEffects
import com.jugglr.app.data.TaskRepository
import com.jugglr.app.mail.MailSuggestions
import com.jugglr.app.reminder.ReminderScheduler
import com.jugglr.app.timer.TimerController
import com.jugglr.app.voice.VoskEngine
import com.jugglr.app.widget.JugglrWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class JugglrApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.timer.createChannels()
        // One-off (November 2026): tasks added from mail get their summary as the title.
        if (!graph.settings.mailTitlesFixed) {
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                graph.repository.retitleMailTasks()
                graph.settings.mailTitlesFixed = true
            }
        }
        // One-off (November 2026): future alarms move from Waiting On to the new Calendar list.
        if (!graph.settings.waitingAlarmsMoved) {
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                graph.repository.moveWaitingAlarmsToCalendar()
                graph.settings.waitingAlarmsMoved = true
            }
        }
    }
}

/** Hand-wired dependencies shared by the activities, receivers and the widget. */
class AppGraph(context: Context) {
    val timer = TimerController(context)
    val reminders = ReminderScheduler(context, timer)
    val alarms = AlarmScheduler(context, timer)
    val voice by lazy { VoskEngine(context) }
    val settings = Settings(context)
    val mail = MailSuggestions(context)
    val repository = TaskRepository(
        JugglrDb.build(context).taskDao(),
        object : TaskEffects {
            override suspend fun afterChange(changed: List<Task>, removedIds: List<Long>, running: Task?) {
                timer.sync(running)
                changed.forEach { reminders.sync(it); alarms.sync(it) }
                removedIds.forEach { reminders.cancel(it); alarms.remove(it) }
                JugglrWidget.refresh(context)
            }
        },
    )
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("jugglr", Context.MODE_PRIVATE)

    var mailTitlesFixed: Boolean
        get() = prefs.getBoolean("mail_titles_fixed", false)
        set(value) = prefs.edit().putBoolean("mail_titles_fixed", value).apply()

    var waitingAlarmsMoved: Boolean
        get() = prefs.getBoolean("waiting_alarms_moved", false)
        set(value) = prefs.edit().putBoolean("waiting_alarms_moved", value).apply()

    var exportRecipient: String
        get() = prefs.getString("export_recipient", "").orEmpty()
        set(value) = prefs.edit().putString("export_recipient", value.trim()).apply()
}

val Context.graph: AppGraph get() = (applicationContext as JugglrApp).graph

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Runs suspending work from a receiver while keeping the broadcast alive until it finishes. */
fun BroadcastReceiver.launchAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    receiverScope.launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}
