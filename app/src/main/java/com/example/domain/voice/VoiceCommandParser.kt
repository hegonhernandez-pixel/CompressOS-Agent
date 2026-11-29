package com.example.domain.voice

import com.example.domain.model.RemoteCommand
import com.example.domain.model.TargetPlatform

data class ParsedVoiceCommand(
    val command: RemoteCommand,
    val queryPayload: String? = null,
    val normalizedText: String,
    val targetPlatformHint: TargetPlatform? = null,
    val repeatCount: Int = 1,
    val serverActionPath: String = "/cmd/${command.actionId}"
)

object VoiceCommandParser {

    fun normalize(raw: String): String = VoiceCommandAnalysisEngine.normalize(raw)

    fun parse(rawTranscript: String): ParsedVoiceCommand? {
        val result = VoiceCommandAnalysisEngine.analyze(rawTranscript) ?: return null
        return ParsedVoiceCommand(
            command = result.command,
            queryPayload = result.queryPayload,
            normalizedText = result.normalizedTranscript,
            targetPlatformHint = result.targetPlatformHint,
            repeatCount = result.repeatCount,
            serverActionPath = result.serverActionPath
        )
    }
}
