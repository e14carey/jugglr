package com.jugglr.app.timer

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jugglr.app.graph
import com.jugglr.app.launchAsync
import com.jugglr.app.reminder.ReminderScheduler

/** Handles notification buttons (Pause, Done) and the time-up alarm. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1)
        if (taskId < 0) return
        val graph = context.graph
        launchAsync {
            when (intent.action) {
                TimerController.ACTION_PAUSE -> graph.repository.pauseTimer(taskId)
                TimerController.ACTION_DONE -> {
                    graph.repository.complete(taskId)
                    graph.timer.cancel(TimerController.NOTIFICATION_TIME_UP)
                    graph.timer.cancel(ReminderScheduler.notificationId(taskId))
                }
                TimerController.ACTION_TIME_UP -> {
                    val task = graph.repository.get(taskId)
                    val remaining = task?.remainingMs(System.currentTimeMillis())
                    if (task != null && task.isRunning && remaining != null && remaining <= 1_000) {
                        graph.timer.timeUp(task)
                        graph.timer.sync(task)
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_TASK_ID = "taskId"
        private val actions = listOf(
            TimerController.ACTION_PAUSE, TimerController.ACTION_DONE, TimerController.ACTION_TIME_UP,
        )

        fun pending(
            context: Context,
            action: String,
            taskId: Long,
            requestCode: Int = (taskId * actions.size + actions.indexOf(action) + 1).toInt(),
        ): PendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, TimerReceiver::class.java).setAction(action).putExtra(EXTRA_TASK_ID, taskId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
