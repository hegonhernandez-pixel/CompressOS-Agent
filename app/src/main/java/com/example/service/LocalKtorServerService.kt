package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.CompressoApp
import com.example.MainActivity
import com.example.R
import com.example.domain.model.CommandLogEntry
import com.example.domain.model.CommandSource
import com.example.domain.model.RemoteSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano dedicado para mantener el servidor local Ktor (puerto 8899)
 * activo recibiendo peticiones de control de YouTube/Facebook y detectando clientes en la red.
 */
class LocalKtorServerService : Service() {

    companion object {
        const val CHANNEL_ID = "compresso_ktor_server_channel"
        const val NOTIFICATION_ID = 8900

        const val ACTION_START = "com.example.action.KTOR_SERVER_START"
        const val ACTION_STOP = "com.example.action.KTOR_SERVER_STOP"

        fun start(context: Context) {
            val intent = Intent(context, LocalKtorServerService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocalKtorServerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentSettings = RemoteSettings()
    private var settingsJob: Job? = null
    private var clientsJob: Job? = null
    private var isStarted = false

    private val container get() = (application as CompressoApp).container

    override fun onCreate() {
        super.onCreate()
        createChannel()

        settingsJob = scope.launch {
            container.settingsRepository.settingsFlow.collectLatest { settings ->
                val restartNeeded = isStarted &&
                    (settings.port != currentSettings.port || settings.authToken != currentSettings.authToken)
                currentSettings = settings
                if (restartNeeded) {
                    startKtorServerInternal()
                }
            }
        }

        clientsJob = scope.launch {
            container.ktorLocalServer.connectedClients.collectLatest { clients ->
                container.voiceBus.updateLocalServerState {
                    it.copy(
                        connectedClients = clients,
                        totalRequestsHandled = container.ktorLocalServer.totalRequests.value
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServerCompletely()
            return START_NOT_STICKY
        }
        startForegroundAndServer()
        return START_STICKY
    }

    private fun startForegroundAndServer() {
        val localIp = container.lanScanner.getLocalWifiIpv4()
        val notification = buildNotification(
            "Servidor Ktor activo · $localIp:${currentSettings.port}",
            "${container.ktorLocalServer.registeredRoutes.size} rutas · Detección de clientes activa"
        )

        if (!isStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isStarted = true
        }

        startKtorServerInternal()
    }

    private fun startKtorServerInternal() {
        val localIp = container.lanScanner.getLocalWifiIpv4()
        val cidr = container.lanScanner.getSubnetCidr(localIp)

        runCatching {
            container.ktorLocalServer.start(
                port = currentSettings.port,
                authToken = currentSettings.authToken
            )
            container.voiceBus.updateLocalServerState {
                it.copy(
                    isRunning = true,
                    port = currentSettings.port,
                    localIpAddress = localIp,
                    subnetCidr = cidr,
                    registeredRoutes = container.ktorLocalServer.registeredRoutes,
                    lastError = null
                )
            }
            container.voiceBus.appendLog { id ->
                CommandLogEntry(
                    id = id,
                    timestampMs = System.currentTimeMillis(),
                    source = CommandSource.SYSTEM,
                    transcript = "Servidor Ktor iniciado",
                    command = null,
                    success = true,
                    httpSummary = "Escuchando en http://$localIp:${currentSettings.port} (${container.ktorLocalServer.registeredRoutes.size} rutas)"
                )
            }
        }.onFailure { err ->
            container.voiceBus.updateLocalServerState {
                it.copy(
                    isRunning = false,
                    lastError = err.localizedMessage ?: "No se pudo abrir el puerto ${currentSettings.port}"
                )
            }
        }
    }

    private fun stopServerCompletely() {
        container.ktorLocalServer.stop()
        container.voiceBus.updateLocalServerState {
            it.copy(isRunning = false)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        isStarted = false
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Servidor Local Ktor (Puerto 8899)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Gestiona peticiones HTTP locales y detección de clientes en red."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, subtitle: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, LocalKtorServerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        settingsJob?.cancel()
        clientsJob?.cancel()
        container.ktorLocalServer.stop()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
