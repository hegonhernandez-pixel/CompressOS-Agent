package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.ai.AiChatMessage
import com.example.ai.AiMode
import com.example.ai.AiResult
import com.example.ai.FirebaseAiRepository
import com.example.data.network.LocalServerUiState
import com.example.domain.model.CommandLogEntry
import com.example.domain.model.CommandSource
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.RemoteCommand
import com.example.domain.model.RemoteSettings
import com.example.domain.model.TargetPlatform
import com.example.domain.model.VoiceAssistantUiState
import com.example.service.VoskModelState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(
    private val container: AppContainer
) : ViewModel() {

    val settings: StateFlow<RemoteSettings> = container.settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = RemoteSettings()
        )

    val voiceState: StateFlow<VoiceAssistantUiState> = container.voiceBus.voiceState
    val connectionStatus: StateFlow<ConnectionStatus> = container.voiceBus.connectionStatus
    val localServerState: StateFlow<LocalServerUiState> = container.voiceBus.localServerState
    val isWifiConnected: StateFlow<Boolean> = container.networkMonitor.isWifiConnected
    val commandLogs: StateFlow<List<CommandLogEntry>> = container.voiceBus.logs
    val voskModelState: StateFlow<VoskModelState> = container.voskModelManager.state

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _selectedAiMode = MutableStateFlow(AiMode.FAST)
    val selectedAiMode: StateFlow<AiMode> = _selectedAiMode.asStateFlow()

    private val _isAiLoading = MutableStateFlow(false)
    val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()

    private val _ttsNotice = MutableStateFlow<String?>(null)
    val ttsNotice: StateFlow<String?> = _ttsNotice.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            AiChatMessage(
                id = 1L,
                isUser = false,
                text = "Hola. Estoy conectado a Gemini mediante Firebase AI Logic. Puedo ayudarte con búsquedas web, dudas sobre comandos o diagnóstico de red 8899.",
                isDemoNotice = true
            )
        )
    )
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    val isCloudAiEnabled: Boolean
        get() = container.aiRepository.isCloudAiEnabled

    init {
        container.networkMonitor.start()
        val localIp = container.lanScanner.getLocalWifiIpv4()
        container.voiceBus.updateLocalServerState {
            it.copy(
                localIpAddress = localIp,
                subnetCidr = container.lanScanner.getSubnetCidr(localIp),
                registeredRoutes = container.ktorLocalServer.registeredRoutes
            )
        }
        viewModelScope.launch {
            container.networkMonitor.wifiReconnectedEvents.collectLatest {
                val refreshedIp = container.lanScanner.getLocalWifiIpv4()
                container.voiceBus.updateLocalServerState {
                    it.copy(
                        localIpAddress = refreshedIp,
                        subnetCidr = container.lanScanner.getSubnetCidr(refreshedIp)
                    )
                }
                if (settings.value.autoReconnectWifi) {
                    testConnection()
                }
            }
        }
    }

    fun scanLan24Network() {
        if (localServerState.value.isScanningNetwork) return
        viewModelScope.launch {
            val localIp = container.lanScanner.getLocalWifiIpv4()
            val cidr = container.lanScanner.getSubnetCidr(localIp)
            container.voiceBus.updateLocalServerState {
                it.copy(
                    isScanningNetwork = true,
                    localIpAddress = localIp,
                    subnetCidr = cidr
                )
            }
            val currentSettings = settings.value
            val found = container.lanScanner.scanSubnet24(
                targetPort = currentSettings.port,
                extraProbeIps = listOf(currentSettings.hostIp).filter { it.isNotBlank() }
            )
            container.voiceBus.updateLocalServerState {
                it.copy(
                    isScanningNetwork = false,
                    discoveredHosts = found
                )
            }
            container.voiceBus.appendLog { id ->
                CommandLogEntry(
                    id = id,
                    timestampMs = System.currentTimeMillis(),
                    source = CommandSource.SYSTEM,
                    transcript = "Escaneo de red $cidr:${currentSettings.port}",
                    command = null,
                    success = true,
                    httpSummary = "${found.size} host(s) detectado(s) con puerto ${currentSettings.port} abierto"
                )
            }
        }
    }

    fun selectDiscoveredHost(ip: String, port: Int) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings {
                it.copy(hostIp = ip, port = port)
            }
            testConnection()
        }
    }

    fun testConnection() {
        viewModelScope.launch {
            _isTestingConnection.value = true
            container.voiceBus.updateConnectionStatus(ConnectionStatus.Connecting)
            val currentSettings = settings.value
            val status = container.remoteClient.ping(currentSettings)
            container.voiceBus.updateConnectionStatus(status)
            container.voiceBus.appendLog { id ->
                CommandLogEntry(
                    id = id,
                    timestampMs = System.currentTimeMillis(),
                    source = CommandSource.SYSTEM,
                    transcript = "Prueba de conexión ${currentSettings.baseUrl}",
                    command = null,
                    success = status is ConnectionStatus.Connected,
                    httpSummary = when (status) {
                        is ConnectionStatus.Connected -> "Conectado (${status.latencyMs} ms) · ${status.serverSummary}"
                        is ConnectionStatus.Error -> status.message
                        else -> "Sin respuesta"
                    },
                    latencyMs = (status as? ConnectionStatus.Connected)?.latencyMs ?: 0L
                )
            }
            _isTestingConnection.value = false
        }
    }

    fun sendRemoteCommand(command: RemoteCommand, queryPayload: String? = null) {
        if (command == RemoteCommand.STOP_LISTENING) {
            container.voiceBus.appendLog { id ->
                CommandLogEntry(
                    id = id,
                    timestampMs = System.currentTimeMillis(),
                    source = CommandSource.UI_BUTTON,
                    transcript = command.displayName,
                    command = command,
                    success = true,
                    httpSummary = "Acción local de detención"
                )
            }
            return
        }

        viewModelScope.launch {
            val currentSettings = settings.value
            container.ktorLocalServer.enqueueLocalAction(
                command = command,
                platform = currentSettings.targetPlatform,
                query = queryPayload,
                sourceIp = "ui-android"
            )
            val result = container.remoteClient.sendCommand(
                command = command,
                queryPayload = queryPayload,
                settings = currentSettings
            )
            if (result.success) {
                container.voiceBus.updateConnectionStatus(
                    ConnectionStatus.Connected(
                        latencyMs = result.latencyMs,
                        serverSummary = "${result.methodUsed} ${result.httpCode ?: 200}"
                    )
                )
                if (currentSettings.ttsConfirmEnabled) {
                    container.localTtsSpeaker.speak(command.displayName)
                }
            } else {
                container.voiceBus.updateConnectionStatus(
                    ConnectionStatus.Error(result.message)
                )
            }
            container.voiceBus.appendLog { id ->
                CommandLogEntry(
                    id = id,
                    timestampMs = System.currentTimeMillis(),
                    source = CommandSource.UI_BUTTON,
                    transcript = queryPayload?.let { "${command.displayName}: $it" } ?: command.displayName,
                    command = command,
                    queryPayload = queryPayload,
                    success = result.success,
                    httpSummary = result.message,
                    latencyMs = result.latencyMs
                )
            }
        }
    }

    fun setTargetPlatform(platform: TargetPlatform) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings { it.copy(targetPlatform = platform) }
        }
    }

    fun updateSettings(transform: (RemoteSettings) -> RemoteSettings) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings(transform)
        }
    }

    fun downloadVoskModel() {
        viewModelScope.launch {
            container.voskModelManager.downloadOfficialSpanishModel()
        }
    }

    fun importVoskModel(uri: Uri) {
        viewModelScope.launch {
            container.voskModelManager.importModelZip(uri)
        }
    }

    fun removeVoskModel() {
        viewModelScope.launch {
            container.voskModelManager.removeModel()
        }
    }

    fun clearLogs() {
        container.voiceBus.clearLogs()
    }

    fun selectAiMode(mode: AiMode) {
        _selectedAiMode.value = mode
    }

    fun sendAiMessage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank() || _isAiLoading.value) return

        val mode = _selectedAiMode.value
        val userMessage = AiChatMessage(
            id = System.currentTimeMillis(),
            isUser = true,
            text = trimmed,
            mode = mode
        )
        val updatedHistory = _chatMessages.value + userMessage
        val replyId = System.currentTimeMillis() + 1L
        _chatMessages.value = updatedHistory
        _isAiLoading.value = true

        viewModelScope.launch {
            val repo = container.aiRepository
            if (repo is FirebaseAiRepository) {
                try {
                    var hasCreatedBubble = false
                    repo.streamMessage(updatedHistory, trimmed, mode).collect { accumulated ->
                        if (!hasCreatedBubble) {
                            hasCreatedBubble = true
                            _chatMessages.update { list ->
                                list + AiChatMessage(
                                    id = replyId,
                                    isUser = false,
                                    text = accumulated,
                                    mode = mode
                                )
                            }
                        } else {
                            _chatMessages.update { list ->
                                list.map { msg ->
                                    if (msg.id == replyId) msg.copy(text = accumulated) else msg
                                }
                            }
                        }
                    }
                    if (!hasCreatedBubble) {
                        _chatMessages.update { list ->
                            list + AiChatMessage(
                                id = replyId,
                                isUser = false,
                                text = "Error: El modelo devolvió una respuesta vacía.",
                                mode = mode
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _chatMessages.update { list ->
                        val errorText = "Error de Firebase AI: ${e.localizedMessage ?: "No se pudo completar la solicitud."}"
                        if (list.any { it.id == replyId }) {
                            list.map { if (it.id == replyId) it.copy(text = errorText) else it }
                        } else {
                            list + AiChatMessage(id = replyId, isUser = false, text = errorText, mode = mode)
                        }
                    }
                }
            } else {
                when (val result = repo.sendMessage(updatedHistory, trimmed, mode)) {
                    is AiResult.Success -> {
                        _chatMessages.update { list ->
                            list + AiChatMessage(
                                id = replyId,
                                isUser = false,
                                text = result.text,
                                mode = mode,
                                isDemoNotice = result.isDemoPlaceholder
                            )
                        }
                    }
                    is AiResult.Error -> {
                        _chatMessages.update { list ->
                            list + AiChatMessage(
                                id = replyId,
                                isUser = false,
                                text = "Error: ${result.message}",
                                mode = mode
                            )
                        }
                    }
                }
            }
            _isAiLoading.value = false
        }
    }

    fun speakMessage(text: String) {
        viewModelScope.launch {
            val preview = container.aiRepository.prepareSpeech(text)
            _ttsNotice.value = preview.notice
            container.localTtsSpeaker.speak(preview.textToSpeak)
        }
    }

    fun dismissTtsNotice() {
        _ttsNotice.value = null
    }

    fun clearAiChat() {
        _chatMessages.value = listOf(
            AiChatMessage(
                id = System.currentTimeMillis(),
                isUser = false,
                text = "Conversación reiniciada. Escribe una consulta o comando para Gemini.",
                isDemoNotice = true
            )
        )
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
