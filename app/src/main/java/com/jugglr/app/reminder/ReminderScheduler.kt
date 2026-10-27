package com.jugglr.app.reminder

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jugglr.app.R
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.graph
import com.jugglr.app.launchAsync
import com.jugglr.app.timer.TimerController

/** One exact alarm per task with a future reminder; cleared when the task is done or deleted. */
class ReminderScheduler(private val context: Context, private val timer: TimerController) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun sync(task: Task, now: Long = System.currentTimeMillis()) {
        val at = task.reminderAt
        if (at != null && at > now && task.mode != Mode.DONE) {
            timer.scheduleExact(at, pending(task.id))
        } else {
            cancel(task.id)
        }
    }

    fun cancel(taskId: Long) = alarms.cancel(pending(taskId))

    fun notify(task: Task) {
        val notification = Notification.Builder(context, TimerController.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(task.title)
            .setContentText(if (task.notes.isBlank()) "Reminder · ${task.mode.label}" else task.notes)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(timer.openApp())
            .addAction(timer.action(task.id, TimerController.ACTION_DONE, "Done"))
            .build()
        timer.post(notificationId(task.id), notification)
    }

    private fun pending(taskId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        taskId.toInt(),
        Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_TASK_ID, taskId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val EXTRA_TASK_ID = "taskId"
        fun notificationId(taskId: Long): Int = 1_000 + taskId.toInt()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1)
        val graph = context.graph
        launchAsync {
            val task = graph.repository.get(taskId) ?: return@launchAsync
            if (task.mode != Mode.DONE) graph.reminders.notify(task)
        }
    }
}

/** Alarms do not survive a reboot or app update, so put them back from the database. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val graph = context.graph
        launchAsync {
            val tasks = graph.repository.all()
            tasks.forEach { graph.reminders.sync(it); graph.alarms.sync(it) }
            graph.timer.sync(tasks.firstOrNull { it.isRunning })
        }
    }
}
