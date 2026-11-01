package com.jugglr.app.mail

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jugglr.app.graph
import com.jugglr.app.launchAsync
import com.jugglr.app.widget.JugglrWidget

/**
 * llmr's "new suggestions" broadcast. The manifest requires the sender to hold llmr's signature
 * permission, so only llmr can trigger it. Posts one quiet notification; the suggestions themselves
 * are read from llmr's provider when Jugglr opens.
 */
class NewSummariesReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MailContract.ACTION_NEW_SUMMARIES) return
        val count = intent.getIntExtra(MailContract.EXTRA_COUNT, 0)
        launchAsync {
            JugglrWidget.refresh(context)
            if (count <= 0) return@launchAsync
            val notifications = context.getSystemService(NotificationManager::class.java)
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL, "Email suggestions", NotificationManager.IMPORTANCE_LOW),
            )
            val text = if (count == 1) "1 important email to review" else "$count important emails to review"
            notifications.notify(
                NOTIFICATION_ID,
                Notification.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_email)
                    .setContentTitle("From mail")
                    .setContentText(text)
                    .setContentIntent(context.graph.timer.openApp())
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }

    companion object {
        const val CHANNEL = "mail"
        private const val NOTIFICATION_ID = 7301
    }
}
