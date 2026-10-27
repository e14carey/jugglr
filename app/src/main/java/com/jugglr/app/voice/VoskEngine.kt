package com.jugglr.app.voice

import android.content.Context
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface Heard {
    data class Partial(val text: String) : Heard
    data class Final(val text: String) : Heard
}

/**
 * Offline speech recognition with the bundled Vosk model. The model is copied out of the APK
 * assets once (StorageService skips the copy when its uuid matches) and kept loaded afterwards.
 */
class VoskEngine(private val context: Context) {
    private val lock = Mutex()
    private var model: Model? = null
    private var service: SpeechService? = null

    suspend fun prepare(): Model = lock.withLock {
        model ?: suspendCancellableCoroutine<Model> { cont ->
            StorageService.unpack(
                context, MODEL_ASSET, "model",
                { loaded -> cont.resume(loaded) },
                { error -> cont.resumeWithException(error) },
            )
        }.also { model = it }
    }

    /**
     * Listens for one utterance. Emits partial transcripts, then a final one when Vosk detects
     * the end of speech, [stop] is called, or [timeoutMs] passes; the flow completes after that.
     */
    fun listen(timeoutMs: Int = 12_000): Flow<Heard> = callbackFlow {
        val recognizer = Recognizer(prepare(), SAMPLE_RATE)
        val speech = SpeechService(recognizer, SAMPLE_RATE)
        service = speech
        var lastPartial = ""
        speech.startListening(object : RecognitionListener {
            override fun onPartialResult(hypothesis: String) {
                lastPartial = JSONObject(hypothesis).optString("partial")
                trySend(Heard.Partial(lastPartial))
            }

            override fun onResult(hypothesis: String) {
                val text = JSONObject(hypothesis).optString("text")
                // Vosk reports an empty result for leading silence; keep listening for speech.
                if (text.isNotBlank()) {
                    trySend(Heard.Final(text))
                    close()
                }
            }

            override fun onFinalResult(hypothesis: String) {
                trySend(Heard.Final(JSONObject(hypothesis).optString("text")))
                close()
            }

            override fun onError(exception: Exception) {
                close(exception)
            }

            override fun onTimeout() {
                trySend(Heard.Final(lastPartial))
                close()
            }
        }, timeoutMs)
        awaitClose {
            speech.stop()
            speech.shutdown()
            recognizer.close()
            if (service === speech) service = null
        }
    }

    /** Ends listening early; the final transcript is still delivered. */
    fun stop() {
        service?.stop()
    }

    companion object {
        const val MODEL_ASSET = "model-en-us"
        private const val SAMPLE_RATE = 16_000f
    }
}
