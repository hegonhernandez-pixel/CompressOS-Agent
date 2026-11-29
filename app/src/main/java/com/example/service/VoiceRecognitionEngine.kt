package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.concurrent.atomic.AtomicLong

interface VoiceRecognitionEngine {
    interface Listener {
        fun onEngineReady(isOnDevice: Boolean)
        fun onTranscript(utteranceId: Long, text: String, isFinal: Boolean)
        fun onRmsChanged(rmsdB: Float)
        fun onFatalError(message: String)
    }

    fun start(languageTag: String, preferOffline: Boolean, listener: Listener)
    fun stop()
    fun destroy()
}

class AndroidSpeechRecognitionEngine(
    private val context: Context
) : VoiceRecognitionEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val utteranceSequence = AtomicLong(1L)

    private var speechRecognizer: SpeechRecognizer? = null
    private var listener: VoiceRecognitionEngine.Listener? = null
    private var currentLanguageTag: String = "es-MX"
    private var currentPreferOffline: Boolean = true
    private var isRunning = false
    private var isUsingOnDevice = false
    private var activeUtteranceId = 1L
    private var consecutiveFailures = 0

    private val restartRunnable = Runnable {
        if (isRunning) {
            beginListeningCycle()
        }
    }

    override fun start(
        languageTag: String,
        preferOffline: Boolean,
        listener: VoiceRecognitionEngine.Listener
    ) {
        mainHandler.post {
            this.currentLanguageTag = languageTag
            this.currentPreferOffline = preferOffline
            this.listener = listener
            this.isRunning = true
            this.consecutiveFailures = 0

            if (!SpeechRecognizer.isRecognitionAvailable(context) &&
                !(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
            ) {
                isRunning = false
                listener.onFatalError(
                    "No hay motor de reconocimiento de voz disponible en este dispositivo."
                )
                return@post
            }

            ensureRecognizerCreated(forceStandard = false)
            beginListeningCycle()
        }
    }

    override fun stop() {
        mainHandler.post {
            isRunning = false
            mainHandler.removeCallbacks(restartRunnable)
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.cancel() }
        }
    }

    override fun destroy() {
        mainHandler.post {
            isRunning = false
            mainHandler.removeCallbacks(restartRunnable)
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
            listener = null
        }
    }

    private fun ensureRecognizerCreated(forceStandard: Boolean) {
        if (speechRecognizer != null) return

        val recognizer = if (!forceStandard &&
            currentPreferOffline &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            isUsingOnDevice = true
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            isUsingOnDevice = false
            SpeechRecognizer.createSpeechRecognizer(context)
        }

        recognizer.setRecognitionListener(recognitionListener)
        speechRecognizer = recognizer
        listener?.onEngineReady(isUsingOnDevice)
    }

    private fun beginListeningCycle() {
        if (!isRunning) return
        val recognizer = speechRecognizer ?: return

        activeUtteranceId = utteranceSequence.getAndIncrement()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLanguageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLanguageTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, currentPreferOffline)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1_200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
        }

        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            scheduleRestart(700L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (isRunning) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            consecutiveFailures = 0
            listener?.onEngineReady(isUsingOnDevice)
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            listener?.onRmsChanged(rmsdB)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            if (!isRunning) return

            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    isRunning = false
                    listener?.onFatalError("Permiso de micrófono denegado.")
                }
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    consecutiveFailures = 0
                    scheduleRestart(180L)
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    consecutiveFailures++
                    if (consecutiveFailures >= 4) {
                        runCatching { speechRecognizer?.destroy() }
                        speechRecognizer = null
                        ensureRecognizerCreated(forceStandard = false)
                    }
                    scheduleRestart(850L)
                }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    // Fallback from strict on-device recognizer to standard offline-preferred recognizer
                    if (isUsingOnDevice) {
                        runCatching { speechRecognizer?.destroy() }
                        speechRecognizer = null
                        ensureRecognizerCreated(forceStandard = true)
                        scheduleRestart(250L)
                    } else {
                        scheduleRestart(1200L)
                    }
                }
                SpeechRecognizer.ERROR_AUDIO -> {
                    consecutiveFailures++
                    scheduleRestart(900L)
                }
                else -> {
                    consecutiveFailures++
                    val backoff = (350L * consecutiveFailures.coerceAtMost(6))
                    scheduleRestart(backoff)
                }
            }
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull().orEmpty().trim()
            if (best.isNotEmpty()) {
                listener?.onTranscript(activeUtteranceId, best, isFinal = true)
            }
            if (isRunning) {
                scheduleRestart(110L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull().orEmpty().trim()
            if (best.isNotEmpty()) {
                listener?.onTranscript(activeUtteranceId, best, isFinal = false)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
