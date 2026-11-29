package com.example.domain.voice

import com.example.domain.model.RemoteCommand
import com.example.domain.model.TargetPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandAnalysisEngineTest {

    @Test
    fun `parses vosk partial and final json transcripts`() {
        val partialResult = VoiceCommandAnalysisEngine.analyze("""{"partial": "pausar"}""")
        assertNotNull(partialResult)
        assertEquals(RemoteCommand.PAUSE, partialResult?.command)
        assertEquals("/cmd/pause", partialResult?.serverActionPath)
        assertTrue(partialResult?.isPartial == true)

        val finalResult = VoiceCommandAnalysisEngine.analyze("""{"text": "reproducir"}""")
        assertNotNull(finalResult)
        assertEquals(RemoteCommand.PLAY, finalResult?.command)
        assertEquals("/cmd/play", finalResult?.serverActionPath)
        assertFalse(finalResult?.isPartial == true)
    }

    @Test
    fun `extracts platform hints and routes for youtube and facebook`() {
        val ytNext = VoiceCommandAnalysisEngine.analyze("oye compresso siguiente en youtube")
        assertNotNull(ytNext)
        assertEquals(RemoteCommand.NEXT, ytNext?.command)
        assertEquals(TargetPlatform.YOUTUBE, ytNext?.targetPlatformHint)
        assertEquals("/youtube/next", ytNext?.serverActionPath)

        val fbScroll = VoiceCommandAnalysisEngine.analyze("""{"text":"bajar pagina en facebook"}""")
        assertNotNull(fbScroll)
        assertEquals(RemoteCommand.SCROLL_DOWN, fbScroll?.command)
        assertEquals(TargetPlatform.FACEBOOK, fbScroll?.targetPlatformHint)
        assertEquals("/facebook/scroll_down", fbScroll?.serverActionPath)
    }

    @Test
    fun `parses repeat counts and phonetic tolerances`() {
        val repeatVol = VoiceCommandAnalysisEngine.analyze("subir volumen 3 veces en youtube")
        assertNotNull(repeatVol)
        assertEquals(RemoteCommand.VOLUME_UP, repeatVol?.command)
        assertEquals(3, repeatVol?.repeatCount)
        assertEquals("/youtube/volume_up", repeatVol?.serverActionPath)

        val wordRepeat = VoiceCommandAnalysisEngine.analyze("bajar volumen dos veces")
        assertNotNull(wordRepeat)
        assertEquals(RemoteCommand.VOLUME_DOWN, wordRepeat?.command)
        assertEquals(2, wordRepeat?.repeatCount)

        val phoneticNext = VoiceCommandAnalysisEngine.analyze("siguente")
        assertNotNull(phoneticNext)
        assertEquals(RemoteCommand.NEXT, phoneticNext?.command)

        val phoneticPlay = VoiceCommandAnalysisEngine.analyze("reproduci")
        assertNotNull(phoneticPlay)
        assertEquals(RemoteCommand.PLAY, phoneticPlay?.command)
    }

    @Test
    fun `supports new player commands and browser search`() {
        assertEquals(
            RemoteCommand.THEATER_MODE,
            VoiceCommandAnalysisEngine.analyze("por favor modo cine")?.command
        )
        assertEquals(
            RemoteCommand.CAPTIONS,
            VoiceCommandAnalysisEngine.analyze("poner subtitulos")?.command
        )
        assertEquals(
            RemoteCommand.LIKE_VIDEO,
            VoiceCommandAnalysisEngine.analyze("dar me gusta")?.command
        )
        assertEquals(
            RemoteCommand.STOP_LISTENING,
            VoiceCommandAnalysisEngine.analyze("dejar de escuchar")?.command
        )

        val search = VoiceCommandAnalysisEngine.analyze("buscar musica regional mexicana")
        assertNotNull(search)
        assertEquals(RemoteCommand.SEARCH, search?.command)
        assertEquals("musica regional mexicana", search?.queryPayload)
        assertEquals(1, search?.repeatCount)

        assertNull(VoiceCommandAnalysisEngine.analyze("hola que tal como estas"))
    }
}
