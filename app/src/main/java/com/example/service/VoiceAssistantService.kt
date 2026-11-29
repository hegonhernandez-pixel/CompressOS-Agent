package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.CompressoApp
import com.example.MainActivity
import com.example.R
import com.example.domain.model.CommandSource
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.RemoteCommand
import com.example.domain.model.RemoteSettings
import com.example.domain.model.VoiceServiceStatus
import com.example.domain.voice.CommandDeduplicator
import com.example.domain.voice.VoiceAnalysisResult
import com.example.domain.voice.VoiceCommandAnalysisEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class VoiceAssistantService : Service() {

    companion object {
        const val CHANNEL_ID = "compresso_voice_channel"
        const val NOTIFICATION_ID = 8899

        const val ACTION_START_LISTENING = "com.example.action.START_LISTENING"
        const val ACTION_PAUSE_LISTENING = "com.example.action.PAUSE_LISTENING"
        const val ACTION_RESUME_LISTENING = "com.example.action.RESUME_LISTENING"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"

        private const val WAKE_LOCK_TIMEOUT_MS = 60 * 60 * 1000L // 1 hour, auto-refreshed
        private const val WAKE_LOCK_REFRESH_MS = 30 * 60 * 1000L

        fun start(context: Context) {
            val intent = Intent(context, VoiceAssistantService::class.java).apply {
                action = ACTION_START_LISTENING
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, VoiceAssistantService::class.java).apply {
                action = ACTION_PAUSE_LISTENING
            }
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, VoiceAssistantService::class.java).apply {
                action = ACTION_RESUME_LISTENING
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, VoiceAssistantService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var recognitionEngine: VoiceRecognitionEngine? = null
    private var activeEngineIsVosk: Boolean = false
    private val deduplicator = CommandDeduplicator()

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLockRefreshJob: Job? = null

    private var latestSettings = RemoteSettings()
    private var settingsJob: Job? = null
    private var networkJob: Job? = null
    private var isPaused = false
    private var isForegroundStarted = false

    private val container get() = (application as CompressoApp).container

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        settingsJob = serviceScope.launch {
            container.settingsRepository.settingsFlow.collectLatest { settings ->
                val engineConfigChanged = settings.languageTag != latestSettings.languageTag ||
                    settings.preferOfflineSpeech != latestSettings.preferOfflineSpeech
                latestSettings = settings
                if (!settings.wakeLockEnabled) {
                    releaseLocks()
                } else if (!isPaused && isForegroundStarted) {
                    acquireLocks()
                }
                if (engineConfigChanged && isForegroundStarted && !isPaused) {
                    restartListening()
                }
            }
        }

        networkJob = serviceScope.launch {
            container.networkMonitor.wifiReconnectedEvents.collectLatest {
                if (!latestSettings.autoReconnectWifi) return@collectLatest
                container.voiceBus.updateVoiceState {
                    it.copy(
                        status = if (isPaused) VoiceServiceStatus.PAUSED else VoiceServiceStatus.RECONNECTING
                    )
                }
                updateNotification(getString(R.string.notification_title_reconnecting))
                val pingResult = container.remoteClient.ping(latestSettings)
                container.voiceBus.updateConnectionStatus(pingResult)
                container.voiceBus.appendLog { id ->
                    com.example.domain.model.CommandLogEntry(
                        id = id,
                        timestampMs = System.currentTimeMillis(),
                        source = CommandSource.SYSTEM,
                        transcript = "Reconexión WiFi automática",
                        command = null,
                        success = pingResult is ConnectionStatus.Connected,
                        httpSummary = when (pingResult) {
                            is ConnectionStatus.Connected -> "Reconectado (${pingResult.latencyMs} ms)"
                            is ConnectionStatus.Error -> pingResult.message
                            else -> "Sin respuesta"
                        }
                    )
                }
                if (!isPaused) {
                    container.voiceBus.updateVoiceState {
                        it.copy(status = VoiceServiceStatus.LISTENING)
                    }
                    updateNotification(getString(R.string.notification_title_listening))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopAssistantCompletely()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_LISTENING -> {
                pauseListening()
                return START_STICKY
            }
            ACTION_RESUME_LISTENING -> {
                resumeListening()
                return START_STICKY
            }
            else -> {
                startForegroundAndListen()
                return START_STICKY
            }
        }
    }

    private fun startForegroundAndListen() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            container.voiceBus.updateVoiceState {
                it.copy(
                    status = VoiceServiceStatus.ERROR,
                    isServiceRunning = false,
                    errorMessage = "Falta permiso de micrófono para iniciar el asistente."
                )
            }
            stopSelf()
            return
        }

        val notification = buildNotification(
            title = getString(R.string.notification_title_listening),
            subtitle = "${latestSettings.hostIp}:${latestSettings.port} · Pantalla apagada lista"
        )

        if (!isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        } else {
            updateNotification(getString(R.string.notification_title_listening))
        }

        isPaused = false
        deduplicator.reset()
        if (latestSettings.wakeLockEnabled) {
            acquireLocks()
        }

        container.networkMonitor.start()
        serviceScope.launch {
            val status = container.remoteClient.ping(latestSettings)
            container.voiceBus.updateConnectionStatus(status)
        }

        beginRecognition()
    }

    private fun pauseListening() {
        isPaused = true
        recognitionEngine?.stop()
        releaseLocks()
        container.voiceBus.updateVoiceState {
            it.copy(
                status = VoiceServiceStatus.PAUSED,
                isServiceRunning = true,
                isWakeLockHeld = false,
                audioRmsDb = 0f
            )
        }
        updateNotification(getString(R.string.notification_title_paused))
    }

    private fun resumeListening() {
        if (!isForegroundStarted) {
            startForegroundAndListen()
            return
        }
        isPaused = false
        deduplicator.reset()
        if (latestSettings.wakeLockEnabled) {
            acquireLocks()
        }
        beginRecognition()
        updateNotification(getString(R.string.notification_title_listening))
    }

    private fun restartListening() {
        recognitionEngine?.stop()
        beginRecognition()
    }

    private fun ensureRecognitionEngine(): VoiceRecognitionEngine {
        val voskPath = container.voskModelManager.getModelPath()
        val shouldUseVosk = latestSettings.preferOfflineSpeech && !voskPath.isNullOrBlank()

        val existing = recognitionEngine
        if (existing != null && activeEngineIsVosk == shouldUseVosk) {
            return existing
        }

        existing?.destroy()
        val created = if (shouldUseVosk && voskPath != null) {
            activeEngineIsVosk = true
            VoskSpeechRecognitionEngine(voskPath)
        } else {
            activeEngineIsVosk = false
            AndroidSpeechRecognitionEngine(applicationContext)
        }
        recognitionEngine = created
        return created
    }

    private fun beginRecognition() {
        val engine = ensureRecognitionEngine()
        container.voiceBus.updateVoiceState {
            it.copy(
                status = VoiceServiceStatus.LISTENING,
                isServiceRunning = true,
                isOfflineEngineActive = activeEngineIsVosk,
                errorMessage = null
            )
        }

        engine.start(
            languageTag = latestSettings.languageTag,
            preferOffline = latestSettings.preferOfflineSpeech,
            listener = engineListener
        )
    }

    private val engineListener = object : VoiceRecognitionEngine.Listener {
        override fun onEngineReady(isOnDevice: Boolean) {
            container.voiceBus.updateVoiceState {
                it.copy(isOfflineEngineActive = isOnDevice || activeEngineIsVosk)
            }
        }

        override fun onTranscript(utteranceId: Long, text: String, isFinal: Boolean) {
            container.voiceBus.updateVoiceState {
                if (isFinal) {
                    it.copy(lastFinalTranscript = text, lastPartialTranscript = text)
                } else {
                    it.copy(lastPartialTranscript = text)
                }
            }

            if (!isFinal && !latestSettings.lowLatencyPartialEnabled) {
                return
            }

            val analysis = VoiceCommandAnalysisEngine.analyze(text) ?: return
            val decision = if (activeEngineIsVosk) {
                deduplicator.evaluateContinuousStream(
                    command = analysis.command,
                    query = analysis.queryPayload,
                    isFinal = isFinal
                )
            } else {
                deduplicator.evaluate(
                    utteranceId = utteranceId,
                    command = analysis.command,
                    query = analysis.queryPayload,
                    isFinal = isFinal
                )
            }

            if (decision is CommandDeduplicator.Decision.Allow) {
                handleMatchedCommand(
                    analysis = analysis,
                    rawTranscript = text,
                    isFinal = isFinal
                )
            }
        }

        override fun onRmsChanged(rmsdB: Float) {
            container.voiceBus.updateVoiceState {
                it.copy(audioRmsDb = rmsdB.coerceIn(0f, 12f))
            }
        }

        override fun onFatalError(message: String) {
            // If Vosk fails unexpectedly, fall back gracefully to AndroidSpeechRecognitionEngine
            if (activeEngineIsVosk) {
                recognitionEngine?.destroy()
                recognitionEngine = AndroidSpeechRecognitionEngine(applicationContext)
                activeEngineIsVosk = false
                recognitionEngine?.start(
                    languageTag = latestSettings.languageTag,
                    preferOffline = latestSettings.preferOfflineSpeech,
                    listener = this
                )
                return
            }

            container.voiceBus.updateVoiceState {
                it.copy(
                    status = VoiceServiceStatus.ERROR,
                    errorMessage = message
                )
            }
            updateNotification(message)
        }
    }

    private fun handleMatchedCommand(
        analysis: VoiceAnalysisResult,
        rawTranscript: String,
        isFinal: Boolean
    ) {
        val command = analysis.command
        val queryPayload = analysis.queryPayload
        val source = if (isFinal) CommandSource.VOICE_FINAL else CommandSource.VOICE_PARTIAL

        container.voiceBus.updateVoiceState {
            it.copy(lastMatchedCommand = command)
        }

        if (command == RemoteCommand.STOP_LISTENING) {
            container.voiceBus.appendLog { id ->
                com.example.domain.model.CommandLogEntry(
                    id = id,
                    timestampMs = System.currentTimeMillis(),
                    source = source,
                    transcript = rawTranscript,
                    command = command,
                    success = true,
                    httpSummary = "Asistente detenido por comando de voz"
                )
            }
            stopAssistantCompletely()
            return
        }

        val effectiveSettings = analysis.targetPlatformHint?.let { hint ->
            latestSettings.copy(targetPlatform = hint)
        } ?: latestSettings

        serviceScope.launch {
            var lastResult: com.example.domain.model.CommandDispatchResult? = null
            repeat(analysis.repeatCount) { step ->
                container.ktorLocalServer.enqueueLocalAction(
                    command = command,
                    platform = effectiveSettings.targetPlatform,
                    query = queryPayload,
                    sourceIp = "voice-vosk"
                )
                lastResult = container.remoteClient.sendCommand(
                    command = command,
                    queryPayload = queryPayload,
                    settings = effectiveSettings
                )
                if (step + 1 < analysis.repeatCount) {
                    delay(120L)
                }
            }

            val result = lastResult ?: return@launch
            if (result.success) {
                container.voiceBus.updateConnectionStatus(
                    ConnectionStatus.Connected(
                        latencyMs = result.latencyMs,
                        serverSummary = "${result.methodUsed} ${result.httpCode ?: 200}"
                    )
                )
                if (latestSettings.ttsConfirmEnabled) {
                    container.localTtsSpeaker.speak(command.displayName)
                }
            } else {
                container.voiceBus.updateConnectionStatus(
                    ConnectionStatus.Error(result.message)
                )
            }

            container.voiceBus.appendLog { id ->
                com.example.domain.model.CommandLogEntry(
                    id = id,
                    timestampMs = System.currentTimeMillis(),
                    source = source,
                    transcript = rawTranscript,
                    command = command,
                    queryPayload = queryPayload,
                    success = result.success,
                    httpSummary = "${analysis.serverActionPath} (x${analysis.repeatCount}) · ${result.message}",
                    latencyMs = result.latencyMs
                )
            }

            updateNotification(
                title = getString(R.string.notification_title_listening),
                subtitle = "Último: ${command.displayName} (${if (result.success) "OK" else "Error"})"
            )
        }
    }

    private fun stopAssistantCompletely() {
        isPaused = false
        recognitionEngine?.stop()
        releaseLocks()
        container.voiceBus.updateVoiceState {
            it.copy(
                status = VoiceServiceStatus.IDLE,
                isServiceRunning = false,
                isWakeLockHeld = false,
                audioRmsDb = 0f
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        isForegroundStarted = false
        stopSelf()
    }

    private fun acquireLocks() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wakeLock == null) {
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "CompressoVoice::LockedScreenVoskWakeLock"
            ).apply {
                setReferenceCounted(false)
            }
        }
        if (wakeLock?.isHeld == false) {
            wakeLock?.acquire(WAKE_LOCK_TIMEOUT_MS)
        }

        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        if (wifiLock == null) {
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "CompressoVoice::LockedScreenWifiLock").apply {
                setReferenceCounted(false)
            }
        }
        if (wifiLock?.isHeld == false) {
            wifiLock?.acquire()
        }

        if (wakeLockRefreshJob?.isActive != true) {
            wakeLockRefreshJob = serviceScope.launch {
                while (isActive && latestSettings.wakeLockEnabled && !isPaused) {
                    delay(WAKE_LOCK_REFRESH_MS)
                    if (wakeLock?.isHeld == true) {
                        wakeLock?.acquire(WAKE_LOCK_TIMEOUT_MS)
                    }
                }
            }
        }

        container.voiceBus.updateVoiceState { it.copy(isWakeLockHeld = true) }
    }

    private fun releaseLocks() {
        wakeLockRefreshJob?.cancel()
        wakeLockRefreshJob = null
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null

        runCatching {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        }
        wifiLock = null

        container.voiceBus.updateVoiceState { it.copy(isWakeLockHeld = false) }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(title: String, subtitle: String? = null) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val sub = subtitle ?: "${latestSettings.hostIp}:${latestSettings.port} · Red WiFi local"
        manager.notify(NOTIFICATION_ID, buildNotification(title, sub))
    }

    private fun buildNotification(title: String, subtitle: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VoiceAssistantService::class.java).apply {
                action = if (isPaused) ACTION_RESUME_LISTENING else ACTION_PAUSE_LISTENING
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, VoiceAssistantService::class.java).apply {
                action = ACTION_STOP_SERVICE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleLabel = if (isPaused) {
            getString(R.string.notification_action_resume)
        } else {
            getString(R.string.notification_action_pause)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent)
            .addAction(0, toggleLabel, toggleIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        settingsJob?.cancel()
        networkJob?.cancel()
        recognitionEngine?.destroy()
        recognitionEngine = null
        releaseLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
