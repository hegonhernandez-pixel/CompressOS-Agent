package com.example.domain.voice

import com.example.domain.model.RemoteCommand
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandDeduplicatorTest {

    @Test
    fun `suppresses duplicate partial and final within same utterance`() {
        var now = 1_000L
        val dedup = CommandDeduplicator(clock = { now })

        val d1 = dedup.evaluate(utteranceId = 1L, command = RemoteCommand.NEXT, query = null, isFinal = false)
        assertTrue(d1 is CommandDeduplicator.Decision.Allow)

        now += 150L
        val d2 = dedup.evaluate(utteranceId = 1L, command = RemoteCommand.NEXT, query = null, isFinal = false)
        assertTrue(d2 is CommandDeduplicator.Decision.Suppress)

        now += 200L
        val d3 = dedup.evaluate(utteranceId = 1L, command = RemoteCommand.NEXT, query = null, isFinal = true)
        assertTrue(d3 is CommandDeduplicator.Decision.Suppress)
    }

    @Test
    fun `allows intentional repetition of siguiente in consecutive utterances`() {
        var now = 1_000L
        val dedup = CommandDeduplicator(clock = { now })

        val first = dedup.evaluate(utteranceId = 1L, command = RemoteCommand.NEXT, query = null, isFinal = true)
        assertTrue(first is CommandDeduplicator.Decision.Allow)

        now += 400L
        val second = dedup.evaluate(utteranceId = 2L, command = RemoteCommand.NEXT, query = null, isFinal = false)
        assertTrue(second is CommandDeduplicator.Decision.Allow)

        now += 600L
        val third = dedup.evaluate(utteranceId = 3L, command = RemoteCommand.NEXT, query = null, isFinal = true)
        assertTrue(third is CommandDeduplicator.Decision.Allow)
    }

    @Test
    fun `continuous stream suppresses partial echo on final and resets for next intentional command`() {
        var now = 5_000L
        val dedup = CommandDeduplicator(partialBurstWindowMs = 1_200L, clock = { now })

        val partial1 = dedup.evaluateContinuousStream(RemoteCommand.NEXT, null, isFinal = false)
        assertTrue(partial1 is CommandDeduplicator.Decision.Allow)

        now += 100L
        val partial2 = dedup.evaluateContinuousStream(RemoteCommand.NEXT, null, isFinal = false)
        assertTrue(partial2 is CommandDeduplicator.Decision.Suppress)

        now += 150L
        val finalEcho = dedup.evaluateContinuousStream(RemoteCommand.NEXT, null, isFinal = true)
        assertTrue(finalEcho is CommandDeduplicator.Decision.Suppress)

        // Immediately after final resets, user says "siguiente" again intentionally
        now += 200L
        val intentionalRepeat = dedup.evaluateContinuousStream(RemoteCommand.NEXT, null, isFinal = false)
        assertTrue(intentionalRepeat is CommandDeduplicator.Decision.Allow)
    }
}
