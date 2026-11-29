package com.example.service

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "VoskEngine"

/**
 * Local offline Vosk recognition engine running directly on AudioRecord via Vosk SpeechService.
 * Ideal for continuous locked-screen listening under a partial WakeLock without internet.
 */
class VoskSpeechRecognitionEngine(
    private val modelPath: String
) : VoiceRecognitionEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val initExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val utteranceSequence = AtomicLong(1L)
    private val mapAdapter = Moshi.Builder().build().adapter<Map<String, String>>(
        Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
    )

    private var model: Model? = null
    private var speechService: SpeechService? = null
    private var listener: VoiceRecognitionEngine.Listener? = null

    @Volatile
    private var isStopped = false

    override fun start(
        languageTag: String,
        preferOffline: Boolean,
        listener: VoiceRecognitionEngine.Listener
    ) {
        this.listener = listener
        this.isStopped = false

        initExecutor.execute {
            try {
                val loadedModel = model ?: Model(modelPath).also { model = it }
                if (isStopped) return@execute

                val recognizer = Recognizer(loadedModel, 16000.0f)
                val service = SpeechService(recognizer, 16000.0f)
                speechService = service

                mainHandler.post {
                    if (!isStopped) {
                        listener.onEngineReady(isOnDevice = true)
                        service.startListening(voskListener)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start Vosk engine", e)
                mainHandler.post {
                    listener.onFatalError(
                        "Error iniciando Vosk local: ${e.localizedMessage ?: "modelo inválido"}"
                    )
                }
            }
        }
    }

    override fun stop() {
        isStopped = true
        runCatching { speechService?.stop() }
        runCatching { speechService?.shutdown() }
        speechService = null
    }

    override fun destroy() {
        stop()
        runCatching { model?.close() }
        model = null
        listener = null
        initExecutor.shutdownNow()
    }

    private fun extractField(json: String?, key: String): String {
        if (json.isNullOrBlank()) return ""
        return runCatching {
            mapAdapter.fromJson(json)?.get(key).orEmpty().trim()
        }.getOrDefault("")
    }

    private val voskListener = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String?) {
            val text = extractField(hypothesis, "partial")
            if (text.isNotEmpty()) {
                val id = utteranceSequence.get()
                mainHandler.post {
                    listener?.onTranscript(id, text, isFinal = false)
                }
            }
        }

        override fun onResult(hypothesis: String?) {
            val text = extractField(hypothesis, "text")
            val id = utteranceSequence.getAndIncrement()
            if (text.isNotEmpty()) {
                mainHandler.post {
                    listener?.onTranscript(id, text, isFinal = true)
                }
            }
        }

        override fun onFinalResult(hypothesis: String?) {
            val text = extractField(hypothesis, "text")
            val id = utteranceSequence.getAndIncrement()
            if (text.isNotEmpty()) {
                mainHandler.post {
                    listener?.onTranscript(id, text, isFinal = true)
                }
            }
        }

        override fun onError(exception: Exception?) {
            Log.e(TAG, "Vosk runtime error", exception)
            mainHandler.post {
                listener?.onFatalError(
                    exception?.localizedMessage ?: "Error de micrófono en Vosk."
                )
            }
        }

        override fun onTimeout() {
            // Restart continuous listening automatically on timeout
            if (!isStopped) {
                runCatching { speechService?.startListening(this) }
            }
        }
    }
}
