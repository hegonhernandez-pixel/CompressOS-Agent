package com.example.domain.voice

import com.example.domain.model.RemoteCommand

/**
 * Prevents duplicate command dispatch caused by partial recognition hypotheses
 * within the same speech utterance, while ALWAYS allowing intentional repetition
 * across separate utterances (e.g., "siguiente" -> pause -> "siguiente").
 */
class CommandDeduplicator(
    private val partialBurstWindowMs: Long = 1_400L,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private var activeUtteranceId: Long = -1L
    private var dispatchedInUtterance: RemoteCommand? = null
    private var dispatchedQueryInUtterance: String? = null
    private var lastDispatchTimeMs: Long = 0L

    sealed interface Decision {
        data object Allow : Decision
        data class Suppress(val reason: String) : Decision
    }

    /**
     * Evaluate a parsed command for a specific speech utterance.
     *
     * @param utteranceId Unique identifier incremented each time a new recognition session/turn starts.
     * @param command Parsed canonical command.
     * @param query Optional search query payload.
     * @param isFinal True when emitted from final recognition result, false from partial hypothesis.
     */
    @Synchronized
    fun evaluate(
        utteranceId: Long,
        command: RemoteCommand,
        query: String?,
        isFinal: Boolean
    ): Decision {
        val now = clock()

        // Avoid killing continuous listening prematurely on transient partial noise for STOP_LISTENING
        if (!isFinal && command == RemoteCommand.STOP_LISTENING) {
            return Decision.Suppress("Esperando confirmación final para detener escucha")
        }

        // For search queries, wait for final result so the full search phrase isn't truncated
        if (!isFinal && command == RemoteCommand.SEARCH) {
            return Decision.Suppress("Esperando frase completa de búsqueda")
        }

        if (utteranceId != activeUtteranceId) {
            activeUtteranceId = utteranceId
            dispatchedInUtterance = command
            dispatchedQueryInUtterance = query
            lastDispatchTimeMs = now
            return Decision.Allow
        }

        // Same utterance: suppress duplicate partial/final emissions of the already-dispatched command
        if (dispatchedInUtterance == command && dispatchedQueryInUtterance == query) {
            return Decision.Suppress("Duplicado evitado dentro del mismo segmento de reconocimiento")
        }

        // Different command resolved within same utterance (e.g. partial "siguiente" -> final "siguiente lista"
        // or user corrected immediately): allow if it's a distinct command
        dispatchedInUtterance = command
        dispatchedQueryInUtterance = query
        lastDispatchTimeMs = now
        return Decision.Allow
    }

    /**
     * Variant for continuous non-segmented streams (e.g., Vosk continuous ring-buffer)
     * where utterance boundaries are implicit.
     */
    @Synchronized
    fun evaluateContinuousStream(
        command: RemoteCommand,
        query: String?,
        isFinal: Boolean
    ): Decision {
        val now = clock()

        if (!isFinal && (command == RemoteCommand.STOP_LISTENING || command == RemoteCommand.SEARCH)) {
            return Decision.Suppress("Esperando resultado final del flujo continuo")
        }

        if (isFinal) {
            // If partial already fired for this exact command within the burst window, suppress the echo final
            val wasDispatchedAsPartial =
                dispatchedInUtterance == command &&
                    dispatchedQueryInUtterance == query &&
                    (now - lastDispatchTimeMs) <= partialBurstWindowMs
            // Reset utterance state on final so the user can immediately repeat intentionally!
            dispatchedInUtterance = null
            dispatchedQueryInUtterance = null
            return if (wasDispatchedAsPartial) {
                Decision.Suppress("Eco final suprimido tras ejecución parcial")
            } else {
                lastDispatchTimeMs = now
                Decision.Allow
            }
        }

        // Partial in continuous stream: suppress only if same command fired within burst window
        val isDuplicatePartialBurst =
            dispatchedInUtterance == command &&
                dispatchedQueryInUtterance == query &&
                (now - lastDispatchTimeMs) < partialBurstWindowMs

        if (isDuplicatePartialBurst) {
            return Decision.Suppress("Ráfaga parcial repetida dentro de ventana de protección")
        }

        dispatchedInUtterance = command
        dispatchedQueryInUtterance = query
        lastDispatchTimeMs = now
        return Decision.Allow
    }

    @Synchronized
    fun reset() {
        activeUtteranceId = -1L
        dispatchedInUtterance = null
        dispatchedQueryInUtterance = null
        lastDispatchTimeMs = 0L
    }
}
