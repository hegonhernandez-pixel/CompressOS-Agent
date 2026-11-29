package com.example.domain.voice

import com.example.domain.model.RemoteCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun `parses all required Mexican Spanish commands and aliases`() {
        assertEquals(RemoteCommand.NEXT, VoiceCommandParser.parse("siguiente")?.command)
        assertEquals(RemoteCommand.NEXT, VoiceCommandParser.parse("Otro")?.command)
        assertEquals(RemoteCommand.PREVIOUS, VoiceCommandParser.parse("anterior")?.command)
        assertEquals(RemoteCommand.PREVIOUS, VoiceCommandParser.parse("atrás")?.command)
        assertEquals(RemoteCommand.VOLUME_UP, VoiceCommandParser.parse("subir volumen")?.command)
        assertEquals(RemoteCommand.VOLUME_DOWN, VoiceCommandParser.parse("bajar volumen")?.command)
        assertEquals(RemoteCommand.PAUSE, VoiceCommandParser.parse("pausar")?.command)
        assertEquals(RemoteCommand.PLAY, VoiceCommandParser.parse("reproducir")?.command)
        assertEquals(RemoteCommand.MUTE, VoiceCommandParser.parse("silencio")?.command)
        assertEquals(RemoteCommand.FULLSCREEN, VoiceCommandParser.parse("pantalla completa")?.command)
        assertEquals(RemoteCommand.NEXT_PLAYLIST, VoiceCommandParser.parse("siguiente lista")?.command)
        assertEquals(RemoteCommand.STOP_LISTENING, VoiceCommandParser.parse("dejar de escuchar")?.command)
    }

    @Test
    fun `precedence keeps siguiente lista separate from siguiente`() {
        val nextPlaylist = VoiceCommandParser.parse("Siguiente lista por favor")
        assertEquals(RemoteCommand.NEXT_PLAYLIST, nextPlaylist?.command)

        val browserBack = VoiceCommandParser.parse("Atrás navegador")
        assertEquals(RemoteCommand.BROWSER_BACK, browserBack?.command)
    }

    @Test
    fun `parses browser search with query payload`() {
        val parsed = VoiceCommandParser.parse("Buscar música relajante en vivo")
        assertEquals(RemoteCommand.SEARCH, parsed?.command)
        assertEquals("musica relajante en vivo", parsed?.queryPayload)
    }

    @Test
    fun `ignores unrecognized chatter`() {
        assertNull(VoiceCommandParser.parse("hola cómo está el clima hoy"))
        assertNull(VoiceCommandParser.parse("   "))
    }
}
