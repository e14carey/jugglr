package com.jugglr.app.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.jugglr.app.data.Mode
import com.jugglr.app.export.EmailExporter
import com.jugglr.app.graph
import com.jugglr.app.ui.JugglrTheme
import com.jugglr.app.ui.VoicePanel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lightweight dialog launched from the widget's mic: listen, run one command, close. */
class VoiceCaptureActivity : ComponentActivity() {
    private val session by lazy {
        VoiceSession(
            scope = lifecycleScope,
            engine = graph.voice,
            repo = graph.repository,
            preferredMode = { Mode.NOW },
            onExport = {
                lifecycleScope.launch {
                    EmailExporter.send(this@VoiceCaptureActivity, graph.repository.all(), graph.settings.exportRecipient)
                    finish()
                }
            },
        )
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) session.listen() else session.edit("")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                session.listen()
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        setContent {
            JugglrTheme {
                val state by session.state.collectAsStateWithLifecycle()
                LaunchedEffect(state) {
                    if (state is VoiceState.Result) {
                        delay(3_000)
                        finish()
                    }
                }
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))
                        .clickable(remember { MutableInteractionSource() }, indication = null) { close() },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        modifier = Modifier.fillMaxWidth()
                            .clickable(remember { MutableInteractionSource() }, indication = null) {}
                            .navigationBarsPadding().imePadding(),
                    ) {
                        VoicePanel(state, session, onClose = ::close)
                    }
                }
            }
        }
    }

    private fun close() {
        session.cancel()
        finish()
    }

    override fun onStop() {
        super.onStop()
        // Never keep the microphone open once the dialog is out of sight.
        if (!isChangingConfigurations && session.state.value is VoiceState.Listening) session.cancel()
    }
}
