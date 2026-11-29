package com.example.ai

import kotlinx.coroutines.delay

/**
 * Placeholder implementation used when Firebase AI Logic is not enabled.
 * Never embeds API keys or calls Gemini REST endpoints directly.
 */
class PlaceholderAiRepository : AiRepository {
    override val isCloudAiEnabled: Boolean = false

    override suspend fun sendMessage(
        history: List<AiChatMessage>,
        userPrompt: String,
        mode: AiMode
    ): AiResult {
        delay(280)
        val normalized = userPrompt.lowercase()
        val sampleAnswer = when {
            normalized.contains("siguiente") || normalized.contains("youtube") || normalized.contains("facebook") ->
                "Para avanzar al siguiente video en YouTube o Facebook con la pantalla bloqueada, activa «Escucha continua» en la pestaña Control, verifica tu IP local en el puerto 8899 y di «siguiente» u «otro»."
            normalized.contains("linux") || normalized.contains("windows") || normalized.contains("tv") ->
                "Los receptores locales incluidos soportan Linux Mint (xdotool/playerctl), Windows 10/11 (SendInput) y Android TV (Servicio de Accesibilidad) escuchando en el puerto 8899 por WiFi."
            mode == AiMode.SEARCH ->
                "Búsqueda web de ejemplo para «$userPrompt»: los atajos estándar en YouTube web son Shift+N (siguiente), K/Espacio (pausa/reproducir), M (silencio) y F (pantalla completa)."
            mode == AiMode.THINKING ->
                "Análisis estructurado de ejemplo para «$userPrompt»:\n1. Verificar enlace WiFi LAN en puerto 8899.\n2. Confirmar permiso de micrófono y optimización de batería desactivada.\n3. Usar reconocimiento es-MX con deduplicación parcial."
            else ->
                "Respuesta de ejemplo sobre «$userPrompt»: el control remoto por voz y los comandos multimedia locales funcionan al 100% sin conexión en la red WiFi."
        }

        return AiResult.Success(
            text = "[Modo Demo — Requiere Firebase AI Logic]\n\n$sampleAnswer",
            isDemoPlaceholder = true
        )
    }

    override suspend fun prepareSpeech(text: String): TtsPreviewResult {
        return TtsPreviewResult(
            textToSpeak = text.removePrefix("[Modo Demo — Requiere Firebase AI Logic]").trim(),
            isDemoPlaceholder = true,
            notice = "Síntesis neuronal Gemini TTS requiere habilitar Firebase AI Logic; reproduciendo con motor TTS local del dispositivo."
        )
    }
}
