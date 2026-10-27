package com.jugglr.app.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.jugglr.app.MainActivity
import com.jugglr.app.R
import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import com.jugglr.app.graph
import com.jugglr.app.voice.VoiceCaptureActivity
import com.jugglr.app.voice.minutesLabel

/** Home-screen widget: the top of the Now list plus a mic button for voice commands. */
class JugglrWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val tasks = context.graph.repository.top(Mode.NOW, 4)
        provideContent { GlanceTheme { Content(tasks) } }
    }

    @androidx.compose.runtime.Composable
    private fun Content(tasks: List<Task>) {
        Column(
            modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(20.dp).padding(12.dp),
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Now",
                    modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
                    style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSurface),
                )
                Image(
                    provider = ImageProvider(R.drawable.ic_mic),
                    contentDescription = "Voice command",
                    modifier = GlanceModifier.size(40.dp).background(GlanceTheme.colors.primaryContainer)
                        .cornerRadius(20.dp).padding(8.dp)
                        .clickable(actionStartActivity<VoiceCaptureActivity>()),
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            Column(modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>())) {
                if (tasks.isEmpty()) {
                    Text("Nothing in Now. Tap the mic and say “Now: …”",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant))
                }
                tasks.forEach { task ->
                    Text(
                        "• ${task.title}" + (task.timeLimitMinutes?.let { "  · ${minutesLabel(it)}" } ?: "") +
                            if (task.isRunning) "  ⏱" else "",
                        maxLines = 1,
                        modifier = GlanceModifier.padding(vertical = 2.dp),
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
                    )
                }
            }
        }
    }

    companion object {
        suspend fun refresh(context: Context) {
            runCatching { JugglrWidget().updateAll(context) }
        }
    }
}

class JugglrWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = JugglrWidget()
}
