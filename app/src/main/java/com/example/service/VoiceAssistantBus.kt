package com.example.service

import com.example.data.network.LocalServerUiState
import com.example.domain.model.CommandLogEntry
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.VoiceAssistantUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

class VoiceAssistantBus {

    private val logIdCounter = AtomicLong(1L)

    private val _voiceState = MutableStateFlow(VoiceAssistantUiState())
    val voiceState: StateFlow<VoiceAssistantUiState> = _voiceState.asStateFlow()

    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Disconnected)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _localServerState = MutableStateFlow(LocalServerUiState())
    val localServerState: StateFlow<LocalServerUiState> = _localServerState.asStateFlow()

    private val _logs = MutableStateFlow<List<CommandLogEntry>>(emptyList())
    val logs: StateFlow<List<CommandLogEntry>> = _logs.asStateFlow()

    fun updateVoiceState(transform: (VoiceAssistantUiState) -> VoiceAssistantUiState) {
        _voiceState.update(transform)
    }

    fun updateConnectionStatus(status: ConnectionStatus) {
        _connectionStatus.value = status
    }

    fun updateLocalServerState(transform: (LocalServerUiState) -> LocalServerUiState) {
        _localServerState.update(transform)
    }

    fun appendLog(entryFactory: (Long) -> CommandLogEntry) {
        val id = logIdCounter.getAndIncrement()
        val entry = entryFactory(id)
        _logs.update { current ->
            (listOf(entry) + current).take(150)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
