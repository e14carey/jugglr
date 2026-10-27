package com.jugglr.app.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import com.jugglr.app.R
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.graph
import com.jugglr.app.timer.TimerController
import com.jugglr.app.ui.formatWhen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Rings a task alarm: loops the system alarm sound on the alarm stream and vibrates until the
 * user dismisses or snoozes it (from the notification or [AlarmActivity]), or [TIMEOUT_MS] passes.
 * Only one alarm rings at a time; a new one dismisses the one already ringing.
 */
class AlarmService : Service() {
    // Not cancelled in onDestroy, so a dismiss or snooze still gets saved after the service stops.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val handler = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val vibrator by lazy { getSystemService(VibratorManager::class.java).defaultVibrator }
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var focus: AudioFocusRequest? = null
    private val timeout = Runnable { ringing.value?.let { finish(it.taskId, snooze = false) } }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val taskId = intent?.getLongExtra(EXTRA_TASK_ID, -1) ?: -1
        when (intent?.action) {
            ACTION_RING -> ring(
                Ringing(taskId, intent.getStringExtra(EXTRA_TITLE).orEmpty(), intent.getLongExtra(EXTRA_AT, 0)),
            )
            ACTION_DISMISS -> finish(taskId, snooze = false)
            ACTION_SNOOZE -> finish(taskId, snooze = true)
            ACTION_STOP -> stop()
        }
        if (ringing.value == null) stopSelf()
        return START_NOT_STICKY
    }

    private fun ring(alarm: Ringing) {
        // startForegroundService() must always be answered with startForeground().
        try {
            startForeground(NOTIFICATION_ALARM, notification(alarm), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } catch (e: IllegalStateException) {
            // Not allowed to run in the foreground right now: fall back to an ordinary alert.
            graph.timer.post(NOTIFICATION_ALARM, notification(alarm, TimerController.CHANNEL_ALERTS))
            return
        }
        val previous = ringing.value
        ringingState.value = alarm
        if (previous != null && previous.taskId != alarm.taskId) {
            scope.launch { graph.repository.setAlarm(previous.taskId, null) }
        }
        if (previous == null) startSound()
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, TIMEOUT_MS)
    }

    /** Dismiss clears the task's alarm; snooze moves it [SNOOZE_MS] from now. */
    private fun finish(taskId: Long, snooze: Boolean) {
        if (ringing.value?.taskId == taskId) stop()
        graph.timer.cancel(NOTIFICATION_ALARM) // the fallback alert, when the service could not ring
        val next = if (snooze) System.currentTimeMillis() + SNOOZE_MS else null
        scope.launch { graph.repository.setAlarm(taskId, next) }
    }

    private fun stop() {
        ringingState.value = null
        handler.removeCallbacks(timeout)
        stopSound()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startSound() {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .build()
            .also(audio::requestAudioFocus)
        player = soundUris().firstNotNullOfOrNull { uri ->
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(this@AlarmService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }.getOrNull()
        }
        if (player == null) {
            // No usable ringtone (some emulators have none): a generated tone still makes noise.
            tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME) }.getOrNull()
                ?.apply { startTone(ToneGenerator.TONE_SUP_RINGTONE) }
        }
        vibrator.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 800, 800), 0),
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
        )
    }

    private fun soundUris(): List<Uri> = listOf(
        RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION,
    ).mapNotNull { RingtoneManager.getActualDefaultRingtoneUri(this, it) }

    private fun stopSound() {
        player?.run { runCatching { stop() }; release() }
        player = null
        tone?.release()
        tone = null
        vibrator.cancel()
        focus?.let(audio::abandonAudioFocusRequest)
        focus = null
    }

    private fun notification(alarm: Ringing, channel: String = TimerController.CHANNEL_ALARM): Notification {
        val screen = PendingIntent.getActivity(
            this, 0,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(alarm.title)
            .setContentText("Alarm · ${formatWhen(alarm.at)}")
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(Notification.Action.Builder(null, "Snooze", action(this, ACTION_SNOOZE, alarm.taskId)).build())
            .addAction(Notification.Action.Builder(null, "Dismiss", action(this, ACTION_DISMISS, alarm.taskId)).build())
            .build()
    }

    override fun onDestroy() {
        if (ringing.value != null) {
            ringingState.value = null
            handler.removeCallbacks(timeout)
            stopSound()
        }
        super.onDestroy()
    }

    data class Ringing(val taskId: Long, val title: String, val at: Long)

    companion object {
        const val SNOOZE_MS = 10 * 60_000L
        const val TIMEOUT_MS = 10 * 60_000L
        private const val NOTIFICATION_ALARM = 3
        private const val ACTION_RING = "com.jugglr.app.alarm.RING"
        private const val ACTION_DISMISS = "com.jugglr.app.alarm.DISMISS"
        private const val ACTION_SNOOZE = "com.jugglr.app.alarm.SNOOZE"
        private const val ACTION_STOP = "com.jugglr.app.alarm.STOP"
        private const val EXTRA_TASK_ID = "taskId"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_AT = "at"

        private val ringingState = MutableStateFlow<Ringing?>(null)

        /** The alarm ringing right now, if any; [AlarmActivity] closes when it goes back to null. */
        val ringing: StateFlow<Ringing?> get() = ringingState

        fun ringIntent(context: Context, taskId: Long, title: String, at: Long): Intent =
            Intent(context, AlarmService::class.java).setAction(ACTION_RING)
                .putExtra(EXTRA_TASK_ID, taskId).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_AT, at)

        fun dismiss(context: Context, taskId: Long, snooze: Boolean) {
            context.startService(
                Intent(context, AlarmService::class.java)
                    .setAction(if (snooze) ACTION_SNOOZE else ACTION_DISMISS)
                    .putExtra(EXTRA_TASK_ID, taskId),
            )
        }

        /** Silences a ringing alarm whose task was completed or had its alarm changed elsewhere. */
        fun stopIfStale(context: Context, task: Task) {
            val now = ringingState.value ?: return
            if (now.taskId == task.id && (task.mode == Mode.DONE || task.alarmAt != now.at)) stop(context)
        }

        fun stopIfRinging(context: Context, taskId: Long) {
            if (ringingState.value?.taskId == taskId) stop(context)
        }

        private fun stop(context: Context) {
            context.startService(Intent(context, AlarmService::class.java).setAction(ACTION_STOP))
        }

        private fun action(context: Context, action: String, taskId: Long): PendingIntent = PendingIntent.getService(
            context,
            (taskId * 2 + if (action == ACTION_SNOOZE) 1 else 0).toInt(),
            Intent(context, AlarmService::class.java).setAction(action).putExtra(EXTRA_TASK_ID, taskId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
