package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiRepository"

class FirebaseAiRepository : AiRepository {
    override val isCloudAiEnabled: Boolean = true

    private val systemPrompt = content {
        text(
            "Eres el asistente inteligente integrado en Compresso Voice, una app Android de control remoto multimedia por WiFi (puerto 8899) para YouTube, Facebook y navegador en Linux, Windows y Android TV. Responde en español claro y conciso."
        )
    }

    private val fastModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = systemPrompt
        )
    }

    private val searchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = systemPrompt,
            tools = listOf(Tool.googleSearch())
        )
    }

    private val thinkingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "Eres el asistente de razonamiento profundo de Compresso Voice. Analiza paso a paso problemas de red local (puerto 8899), comandos de voz, Vosk, WakeLock o receptores Linux/Windows/Android TV en español claro."
                )
            }
        )
    }

    override suspend fun sendMessage(
        history: List<AiChatMessage>,
        userPrompt: String,
        mode: AiMode
    ): AiResult {
        return try {
            val model = when (mode) {
                AiMode.FAST -> fastModel
                AiMode.SEARCH -> searchModel
                AiMode.THINKING -> thinkingModel
            }

            val mappedHistory = history
                .filter { !it.isDemoNotice && it.text.isNotBlank() }
                .dropLast(1)
                .map { msg ->
                    content(role = if (msg.isUser) "user" else "model") {
                        text(msg.text)
                    }
                }

            val chat = model.startChat(history = mappedHistory)
            val response = withTimeout(60_000L) {
                chat.sendMessage(userPrompt)
            }
            val answer = response.text?.trim()
            if (!answer.isNullOrBlank()) {
                AiResult.Success(text = answer, isDemoPlaceholder = false)
            } else {
                AiResult.Error("El modelo devolvió una respuesta vacía.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Firebase AI request timed out", e)
            AiResult.Error("Tiempo de espera agotado (60s). Verifica tu conexión e intenta de nuevo.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            AiResult.Error(e.localizedMessage ?: "Error al consultar Gemini mediante Firebase AI Logic.")
        }
    }

    fun streamMessage(
        history: List<AiChatMessage>,
        userPrompt: String,
        mode: AiMode
    ): Flow<String> = flow {
        val model = when (mode) {
            AiMode.FAST -> fastModel
            AiMode.SEARCH -> searchModel
            AiMode.THINKING -> thinkingModel
        }
        val mappedHistory = history
            .filter { !it.isDemoNotice && it.text.isNotBlank() }
            .dropLast(1)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }
        val chat = model.startChat(history = mappedHistory)
        val buffer = StringBuilder()
        withTimeout(60_000L) {
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val piece = chunk.text.orEmpty()
                if (piece.isNotEmpty()) {
                    buffer.append(piece)
                    emit(buffer.toString())
                }
            }
        }
    }

    override suspend fun prepareSpeech(text: String): TtsPreviewResult {
        return TtsPreviewResult(
            textToSpeak = text,
            isDemoPlaceholder = false,
            notice = "Reproduciendo respuesta en voz alta (es-MX)."
        )
    }
}
