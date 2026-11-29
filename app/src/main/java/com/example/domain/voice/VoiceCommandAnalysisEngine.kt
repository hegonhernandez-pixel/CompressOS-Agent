package com.example.domain.voice

import com.example.domain.model.RemoteCommand
import com.example.domain.model.TargetPlatform
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.text.Normalizer

data class VoiceAnalysisResult(
    val command: RemoteCommand,
    val serverActionPath: String,
    val targetPlatformHint: TargetPlatform? = null,
    val queryPayload: String? = null,
    val repeatCount: Int = 1,
    val confidence: Float = 1.0f,
    val normalizedTranscript: String,
    val isPartial: Boolean = false
)

/**
 * Motor de análisis de comandos de voz para transcripciones de Vosk (JSON o texto plano)
 * y del reconocedor en español de México (es-MX). Traduce frases naturales en acciones
 * específicas del servidor local Ktor (/cmd/{accion}, /youtube/{accion}, /facebook/{accion}).
 */
object VoiceCommandAnalysisEngine {

    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonWordRegex = Regex("[^a-z0-9\\s]")
    private val multiSpaceRegex = Regex("\\s+")
    private val repeatDigitRegex = Regex("\\b([1-5])\\s+veces\\b")

    private val mapAdapter by lazy {
        Moshi.Builder().build().adapter<Map<String, String>>(
            Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
        )
    }

    private val politeFillers = listOf(
        "oye compresso",
        "oye asistente",
        "por favor",
        "computadora",
        "asistente",
        "puedes",
        "quiero que",
        "dale a",
        "oye"
    )

    private val numberWords = mapOf(
        "dos veces" to 2,
        "tres veces" to 3,
        "cuatro veces" to 4,
        "cinco veces" to 5
    )

    fun extractTextFromVoskInput(rawInput: String): Pair<String, Boolean> {
        val trimmed = rawInput.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            val parsed = runCatching { mapAdapter.fromJson(trimmed) }.getOrNull()
            if (parsed != null) {
                val partial = parsed["partial"]?.trim().orEmpty()
                if (partial.isNotEmpty()) return partial to true
                val finalText = parsed["text"]?.trim().orEmpty()
                return finalText to false
            }
        }
        return trimmed to false
    }

    fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase().trim(), Normalizer.Form.NFD)
        val noAccents = diacriticsRegex.replace(decomposed, "")
        val clean = nonWordRegex.replace(noAccents, " ")
        return multiSpaceRegex.replace(clean, " ").trim()
    }

    fun analyze(rawInput: String): VoiceAnalysisResult? {
        val (extractedText, isPartialJson) = extractTextFromVoskInput(rawInput)
        var text = normalize(extractedText)
        if (text.isBlank()) return null

        // Detect optional platform context ("... en youtube" / "... en facebook")
        val platformHint = when {
            text.contains("en youtube") || text.endsWith("youtube") && !text.startsWith("abrir") && !text.startsWith("abre") ->
                TargetPlatform.YOUTUBE
            text.contains("en facebook") || text.endsWith("facebook") && !text.startsWith("abrir") && !text.startsWith("abre") ->
                TargetPlatform.FACEBOOK
            text.contains("en android tv") || text.contains("en la tele") ->
                TargetPlatform.ANDROID_TV
            else -> null
        }

        // Detect repeat multiplier ("subir volumen 3 veces", "adelantar dos veces")
        var repeatCount = 1
        repeatDigitRegex.find(text)?.let { match ->
            repeatCount = match.groupValues[1].toIntOrNull()?.coerceIn(1, 5) ?: 1
            text = text.replace(match.value, " ")
        }
        for ((phrase, count) in numberWords) {
            if (text.contains(phrase)) {
                repeatCount = count
                text = text.replace(phrase, " ")
                break
            }
        }

        // Strip polite fillers and trailing platform hint for command matching
        for (filler in politeFillers) {
            text = text.replace(filler, " ")
        }
        if (platformHint == TargetPlatform.YOUTUBE) {
            text = text.replace("en youtube", " ")
        } else if (platformHint == TargetPlatform.FACEBOOK) {
            text = text.replace("en facebook", " ")
        } else if (platformHint == TargetPlatform.ANDROID_TV) {
            text = text.replace("en android tv", " ").replace("en la tele", " ")
        }
        text = multiSpaceRegex.replace(text, " ").trim()
        if (text.isBlank()) return null

        val matched = matchCommand(text) ?: return null
        val (command, queryPayload, confidence) = matched

        val routePrefix = when (platformHint) {
            TargetPlatform.YOUTUBE -> "/youtube"
            TargetPlatform.FACEBOOK -> "/facebook"
            else -> "/cmd"
        }

        return VoiceAnalysisResult(
            command = command,
            serverActionPath = "$routePrefix/${command.actionId}",
            targetPlatformHint = platformHint,
            queryPayload = queryPayload,
            repeatCount = if (command.isLocalOnly || command == RemoteCommand.SEARCH) 1 else repeatCount,
            confidence = confidence,
            normalizedTranscript = text,
            isPartial = isPartialJson
        )
    }

    private data class CommandMatch(
        val command: RemoteCommand,
        val queryPayload: String?,
        val confidence: Float
    )

    private fun matchCommand(text: String): CommandMatch? {
        // 1. Stop listening
        if (
            text.contains("dejar de escuchar") ||
            text.contains("deja de escuchar") ||
            text.contains("detener escucha") ||
            text.contains("detener asistente") ||
            text.contains("apagar microfono") ||
            text.contains("apaga el microfono")
        ) {
            return CommandMatch(RemoteCommand.STOP_LISTENING, null, 0.99f)
        }

        // 2. Playlist navigation (must precede generic "siguiente" / "anterior")
        if (
            text.contains("siguiente lista") ||
            text.contains("otra lista") ||
            text.contains("avanzar lista") ||
            text.contains("siguiente de la lista") ||
            text.contains("proxima lista")
        ) {
            return CommandMatch(RemoteCommand.NEXT_PLAYLIST, null, 0.98f)
        }

        if (
            text.contains("lista anterior") ||
            text.contains("anterior lista") ||
            text.contains("regresar lista")
        ) {
            return CommandMatch(RemoteCommand.PREV_PLAYLIST, null, 0.97f)
        }

        // 3. Browser back (must precede generic "atras")
        if (
            text.contains("atras navegador") ||
            text.contains("navegador atras") ||
            text.contains("pagina anterior") ||
            text.contains("regresar pagina")
        ) {
            return CommandMatch(RemoteCommand.BROWSER_BACK, null, 0.97f)
        }

        if (text.contains("cerrar pestana") || text.contains("cierra pestana")) {
            return CommandMatch(RemoteCommand.CLOSE_TAB, null, 0.96f)
        }

        if (text == "recargar" || text.contains("recargar pagina") || text.contains("actualizar pagina")) {
            return CommandMatch(RemoteCommand.RELOAD_PAGE, null, 0.95f)
        }

        // 4. Open platform shortcuts
        if (text.contains("abrir youtube") || text.contains("abre youtube") || text.contains("ir a youtube")) {
            return CommandMatch(RemoteCommand.OPEN_YOUTUBE, null, 0.98f)
        }
        if (text.contains("abrir facebook") || text.contains("abre facebook") || text.contains("ir a facebook")) {
            return CommandMatch(RemoteCommand.OPEN_FACEBOOK, null, 0.98f)
        }

        // 5. Browser search: "buscar <query>" or "busca <query>"
        val searchPrefixes = listOf("buscar en navegador ", "buscar ", "busca ")
        for (prefix in searchPrefixes) {
            if (text.startsWith(prefix)) {
                val query = text.removePrefix(prefix).trim()
                if (query.isNotBlank()) {
                    return CommandMatch(RemoteCommand.SEARCH, query, 0.95f)
                }
            }
        }

        // 6. Video player features (theater, captions, speed, like)
        if (text.contains("modo cine") || text.contains("modo teatro") || text.contains("vista teatro")) {
            return CommandMatch(RemoteCommand.THEATER_MODE, null, 0.95f)
        }
        if (text.contains("subtitulo") || text.contains("subtitulos") || text.contains("poner subtitulos")) {
            return CommandMatch(RemoteCommand.CAPTIONS, null, 0.95f)
        }
        if (text.contains("mas rapido") || text.contains("acelerar") || text.contains("subir velocidad")) {
            return CommandMatch(RemoteCommand.SPEED_UP, null, 0.94f)
        }
        if (text.contains("mas lento") || text.contains("desacelerar") || text.contains("bajar velocidad")) {
            return CommandMatch(RemoteCommand.SPEED_DOWN, null, 0.94f)
        }
        if (text == "me gusta" || text == "like" || text.contains("dar me gusta") || text.contains("dar like")) {
            return CommandMatch(RemoteCommand.LIKE_VIDEO, null, 0.94f)
        }

        // 7. Fullscreen
        if (
            text.contains("pantalla completa") ||
            text.contains("full screen") ||
            text.contains("fullscreen") ||
            text == "maximizar"
        ) {
            return CommandMatch(RemoteCommand.FULLSCREEN, null, 0.97f)
        }

        // 8. Volume controls
        if (
            text.contains("subir volumen") ||
            text.contains("sube volumen") ||
            text.contains("sube el volumen") ||
            text.contains("subir el volumen") ||
            text.contains("volumen arriba") ||
            text.contains("mas volumen") ||
            text.contains("aumentar volumen")
        ) {
            return CommandMatch(RemoteCommand.VOLUME_UP, null, 0.97f)
        }

        if (
            text.contains("bajar volumen") ||
            text.contains("baja volumen") ||
            text.contains("baja el volumen") ||
            text.contains("bajar el volumen") ||
            text.contains("volumen abajo") ||
            text.contains("menos volumen") ||
            text.contains("reducir volumen")
        ) {
            return CommandMatch(RemoteCommand.VOLUME_DOWN, null, 0.97f)
        }

        // 9. Mute
        if (
            text == "silencio" ||
            text.contains("silenciar") ||
            text.contains("pon silencio") ||
            text.contains("sin sonido") ||
            text == "mute" ||
            text.contains("mutea") ||
            text.contains("mutear")
        ) {
            return CommandMatch(RemoteCommand.MUTE, null, 0.97f)
        }

        // 10. Scroll / Reels navigation
        if (text.contains("bajar pagina") || text == "baja" || text.contains("deslizar abajo")) {
            return CommandMatch(RemoteCommand.SCROLL_DOWN, null, 0.92f)
        }
        if (text.contains("subir pagina") || text == "sube" || text.contains("deslizar arriba")) {
            return CommandMatch(RemoteCommand.SCROLL_UP, null, 0.92f)
        }

        // 11. Pause & Play (including common Vosk Spanish variations)
        if (
            text == "pausar" ||
            text == "pausa" ||
            text == "pausalo" ||
            text.contains("pausar video") ||
            text.contains("pon pausa") ||
            text.contains("detener video")
        ) {
            return CommandMatch(RemoteCommand.PAUSE, null, 0.98f)
        }

        if (
            text == "reproducir" ||
            text == "reproduce" ||
            text == "reproduci" ||
            text == "reanudar" ||
            text == "play" ||
            text.contains("dale play") ||
            text.contains("continuar video") ||
            text.contains("reanudar reproduccion")
        ) {
            return CommandMatch(RemoteCommand.PLAY, null, 0.98f)
        }

        if (text.contains("alternar reproduccion") || text == "play pausa") {
            return CommandMatch(RemoteCommand.PLAY_PAUSE_TOGGLE, null, 0.93f)
        }

        // 12. Seek forward/backward
        if (text == "adelantar" || text == "adelanta" || text == "adelante" || text.contains("adelantar video")) {
            return CommandMatch(RemoteCommand.SEEK_FORWARD, null, 0.95f)
        }
        if (text == "retroceder" || text == "retrocede" || text.contains("retroceder video")) {
            return CommandMatch(RemoteCommand.SEEK_BACKWARD, null, 0.95f)
        }

        // 13. Next & Previous video ("siguiente" / "otro", "anterior" / "atras")
        if (
            text == "siguiente" ||
            text == "siguente" ||
            text == "otro" ||
            text.contains("siguiente video") ||
            text.contains("otro video") ||
            text.contains("pasa al siguiente") ||
            text.contains("cambiar video")
        ) {
            return CommandMatch(RemoteCommand.NEXT, null, 0.98f)
        }

        if (
            text == "anterior" ||
            text == "atras" ||
            text.contains("video anterior") ||
            text.contains("volver atras") ||
            text.contains("regresar video")
        ) {
            return CommandMatch(RemoteCommand.PREVIOUS, null, 0.98f)
        }

        return null
    }
}
