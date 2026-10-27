package com.jugglr.app.timer

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.jugglr.app.MainActivity
import com.jugglr.app.R
import com.jugglr.app.data.Task

/**
 * Shows the running timer as an ongoing notification whose countdown the system renders itself,
 * and sets an exact alarm for when the time limit runs out. Timer state lives in the database,
 * so nothing has to keep running in the background.
 */
class TimerController(private val context: Context) {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun createChannels() {
        notifications.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_TIMER, "Running timer", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
                NotificationChannel(CHANNEL_ALERTS, "Time's up and reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true)
                },
                // AlarmService plays the sound and vibration itself, on the alarm stream.
                NotificationChannel(CHANNEL_ALARM, "Task alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setBypassDnd(true)
                },
            ),
        )
    }

    /** Brings the notification and alarm in line with the running task (or clears them). */
    fun sync(running: Task?, now: Long = System.currentTimeMillis()) {
        alarms.cancel(alarmIntent(running?.id ?: 0)) // one alarm slot, whichever task held it
        if (running == null) {
            notifications.cancel(NOTIFICATION_TIMER)
            return
        }
        val remaining = running.remainingMs(now)
        val countingDown = remaining != null && remaining > 0
        val builder = Notification.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(running.title)
            .setContentText(
                when {
                    remaining == null -> "Timer running"
                    countingDown -> "Time left"
                    else -> "Over time"
                },
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setUsesChronometer(true)
            .setShowWhen(true)
            .setContentIntent(openApp())
            .addAction(action(running.id, ACTION_PAUSE, "Pause"))
            .addAction(action(running.id, ACTION_DONE, "Done"))
        if (countingDown) {
            val end = now + remaining
            builder.setWhen(end).setChronometerCountDown(true)
            scheduleExact(end, alarmIntent(running.id))
        } else {
            // No limit, or already over it: count up the total time spent.
            builder.setWhen(now - running.spentMs(now))
        }
        post(NOTIFICATION_TIMER, builder.build())
    }

    fun timeUp(task: Task) {
        val notification = Notification.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Time's up: ${task.title}")
            .setContentText("The timer is still counting overtime.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .addAction(action(task.id, ACTION_DONE, "Done"))
            .addAction(action(task.id, ACTION_PAUSE, "Pause"))
            .build()
        post(NOTIFICATION_TIME_UP, notification)
    }

    fun scheduleExact(at: Long, intent: PendingIntent) {
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    @SuppressLint("MissingPermission") // Posting silently does nothing until the user allows notifications.
    fun post(id: Int, notification: Notification) {
        if (notifications.areNotificationsEnabled()) notifications.notify(id, notification)
    }

    fun cancel(id: Int) = notifications.cancel(id)

    fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun action(taskId: Long, action: String, label: String): Notification.Action =
        Notification.Action.Builder(null, label, TimerReceiver.pending(context, action, taskId)).build()

    private fun alarmIntent(taskId: Long) = TimerReceiver.pending(context, ACTION_TIME_UP, taskId, requestCode = 0)

    companion object {
        const val CHANNEL_TIMER = "timer"
        const val CHANNEL_ALERTS = "alerts"
        const val CHANNEL_ALARM = "alarm"
        const val NOTIFICATION_TIMER = 1
        const val NOTIFICATION_TIME_UP = 2
        const val ACTION_PAUSE = "com.jugglr.app.PAUSE"
        const val ACTION_DONE = "com.jugglr.app.DONE"
        const val ACTION_TIME_UP = "com.jugglr.app.TIME_UP"
    }
}
