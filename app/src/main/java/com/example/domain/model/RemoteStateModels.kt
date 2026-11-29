package com.example.domain.model

data class RemoteSettings(
    val hostIp: String = "192.168.1.100",
    val port: Int = 8899,
    val authToken: String = "",
    val targetPlatform: TargetPlatform = TargetPlatform.AUTO,
    val httpMethodMode: HttpMethodMode = HttpMethodMode.AUTO_GET_POST,
    val protocolPreset: ProtocolPreset = ProtocolPreset.COMPRESSO_COMPAT,
    val customRouteTemplate: String = "/cmd/{cmd}",
    val languageTag: String = "es-MX",
    val lowLatencyPartialEnabled: Boolean = true,
    val preferOfflineSpeech: Boolean = true,
    val autoReconnectWifi: Boolean = true,
    val wakeLockEnabled: Boolean = true,
    val ttsConfirmEnabled: Boolean = false
) {
    val baseUrl: String
        get() {
            val cleanHost = hostIp.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .trimEnd('/')
            return "http://$cleanHost:$port"
        }
}

enum class VoiceServiceStatus {
    IDLE,
    LISTENING,
    PAUSED,
    RECONNECTING,
    ERROR
}

data class VoiceAssistantUiState(
    val status: VoiceServiceStatus = VoiceServiceStatus.IDLE,
    val isServiceRunning: Boolean = false,
    val isOfflineEngineActive: Boolean = false,
    val isWakeLockHeld: Boolean = false,
    val lastPartialTranscript: String = "",
    val lastFinalTranscript: String = "",
    val lastMatchedCommand: RemoteCommand? = null,
    val audioRmsDb: Float = 0f,
    val errorMessage: String? = null
)

sealed interface ConnectionStatus {
    data object Disconnected : ConnectionStatus
    data object Connecting : ConnectionStatus
    data class Connected(val latencyMs: Long, val serverSummary: String) : ConnectionStatus
    data object WifiLost : ConnectionStatus
    data class Error(val message: String) : ConnectionStatus
}

enum class CommandSource(val label: String) {
    VOICE_PARTIAL("Voz (parcial)"),
    VOICE_FINAL("Voz (final)"),
    UI_BUTTON("Botón"),
    SYSTEM("Sistema")
}

data class CommandLogEntry(
    val id: Long,
    val timestampMs: Long,
    val source: CommandSource,
    val transcript: String,
    val command: RemoteCommand?,
    val queryPayload: String? = null,
    val success: Boolean,
    val httpSummary: String,
    val latencyMs: Long = 0L,
    val deduplicated: Boolean = false
)

data class CommandDispatchResult(
    val success: Boolean,
    val httpCode: Int?,
    val methodUsed: String,
    val urlUsed: String,
    val latencyMs: Long,
    val message: String
)
