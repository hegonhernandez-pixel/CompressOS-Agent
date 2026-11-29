package com.example.ai

enum class AiMode(val label: String, val subtitle: String) {
    FAST("Rápido", "Respuestas de baja latencia"),
    SEARCH("Búsqueda Web", "Datos actualizados con Google Search"),
    THINKING("Pensamiento Alto", "Razonamiento profundo paso a paso")
}

data class AiChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val mode: AiMode = AiMode.FAST,
    val isDemoNotice: Boolean = false
)

sealed interface AiResult {
    data class Success(val text: String, val isDemoPlaceholder: Boolean) : AiResult
    data class Error(val message: String) : AiResult
}

data class TtsPreviewResult(
    val textToSpeak: String,
    val isDemoPlaceholder: Boolean,
    val notice: String
)

interface AiRepository {
    val isCloudAiEnabled: Boolean
    suspend fun sendMessage(
        history: List<AiChatMessage>,
        userPrompt: String,
        mode: AiMode
    ): AiResult

    suspend fun prepareSpeech(text: String): TtsPreviewResult
}
