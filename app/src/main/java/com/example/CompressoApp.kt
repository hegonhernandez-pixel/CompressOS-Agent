package com.example

import android.app.Application
import android.content.Context
import com.example.ai.AiRepository
import com.example.ai.FirebaseAiRepository
import com.example.ai.LocalTtsSpeaker
import com.example.data.network.KtorLocalServer
import com.example.data.network.LanClientScanner
import com.example.data.network.NetworkMonitor
import com.example.data.network.RemoteCommandClient
import com.example.data.preferences.SettingsRepository
import com.example.domain.model.CommandLogEntry
import com.example.domain.model.CommandSource
import com.example.service.VoiceAssistantBus
import com.example.service.VoskModelManager

class AppContainer(context: Context) {
    val settingsRepository = SettingsRepository(context)
    val remoteClient = RemoteCommandClient()
    val networkMonitor = NetworkMonitor(context)
    val voiceBus = VoiceAssistantBus()
    val voskModelManager = VoskModelManager(context)
    val lanScanner = LanClientScanner()
    val aiRepository: AiRepository = FirebaseAiRepository()
    val localTtsSpeaker by lazy { LocalTtsSpeaker(context) }

    val ktorLocalServer = KtorLocalServer { incoming ->
        voiceBus.appendLog { id ->
            CommandLogEntry(
                id = id,
                timestampMs = System.currentTimeMillis(),
                source = CommandSource.SYSTEM,
                transcript = "Ktor ${incoming.routePath} (${incoming.clientIp})",
                command = incoming.command,
                queryPayload = incoming.queryPayload,
                success = true,
                httpSummary = "Recibido en servidor local [${incoming.platform.label}]"
            )
        }
    }
}

class CompressoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}
