package com.jugglr.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.timer.TimerController

/**
 * One alarm-clock alarm per task with a future [Task.alarmAt]. Unlike reminders, these start
 * [AlarmService], which rings until dismissed. Cleared when the task is done or deleted.
 */
class AlarmScheduler(private val context: Context, private val timer: TimerController) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun sync(task: Task, now: Long = System.currentTimeMillis()) {
        AlarmService.stopIfStale(context, task)
        val at = task.alarmAt
        if (at != null && at > now && task.mode != Mode.DONE) {
            val operation = pending(task)
            if (alarms.canScheduleExactAlarms()) {
                // An alarm clock shows in the status bar and is delivered on time even in Doze.
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, timer.openApp()), operation)
            } else {
                timer.scheduleExact(at, operation)
            }
        } else {
            cancel(task.id)
        }
    }

    /** For a deleted task: cancels its alarm and silences it if it is ringing. */
    fun remove(taskId: Long) {
        cancel(taskId)
        AlarmService.stopIfRinging(context, taskId)
    }

    private fun cancel(taskId: Long) = alarms.cancel(pending(Task(id = taskId, title = "", mode = Mode.NOW)))

    // The title and time travel with the alarm so the service can ring without a database read.
    private fun pending(task: Task): PendingIntent = PendingIntent.getForegroundService(
        context,
        task.id.toInt(),
        AlarmService.ringIntent(context, task.id, task.title, task.alarmAt ?: 0),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
