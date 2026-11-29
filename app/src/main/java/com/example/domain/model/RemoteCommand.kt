package com.example.domain.model

enum class TargetPlatform(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    YOUTUBE("youtube", "YouTube"),
    FACEBOOK("facebook", "Facebook"),
    ANDROID_TV("android_tv", "Android TV")
}

enum class HttpMethodMode(val id: String, val label: String) {
    AUTO_GET_POST("auto", "Auto (GET + POST)"),
    GET_ONLY("get", "Solo GET"),
    POST_ONLY("post", "Solo POST")
}

enum class ProtocolPreset(
    val id: String,
    val label: String,
    val description: String
) {
    COMPRESSO_COMPAT(
        id = "compresso_compat",
        label = "Compatible (control.html + POST /command)",
        description = "Prueba rutas GET clásicas y POST JSON /command automáticamente."
    ),
    SIMPLE_GET_PATH(
        id = "simple_get",
        label = "GET Ruta Directa (/{cmd})",
        description = "Envía GET http://IP:8899/{accion}"
    ),
    QUERY_GET(
        id = "query_get",
        label = "GET Query (/command?c={cmd})",
        description = "Envía GET http://IP:8899/command?c={accion}"
    ),
    JSON_POST(
        id = "json_post",
        label = "POST JSON (/command)",
        description = "Envía POST JSON {\"command\":\"...\"} a /command"
    ),
    CUSTOM(
        id = "custom",
        label = "Ruta personalizada",
        description = "Usa tu plantilla propia con {cmd} (ej. /cmd/{cmd})"
    )
}

enum class RemoteCommand(
    val actionId: String,
    val displayName: String,
    val voiceExamples: String,
    val legacyGetPath: String
) {
    NEXT(
        actionId = "next",
        displayName = "Siguiente video",
        voiceExamples = "«Siguiente» · «Otro»",
        legacyGetPath = "/next"
    ),
    PREVIOUS(
        actionId = "previous",
        displayName = "Video anterior",
        voiceExamples = "«Anterior» · «Atrás»",
        legacyGetPath = "/previous"
    ),
    VOLUME_UP(
        actionId = "volume_up",
        displayName = "Subir volumen",
        voiceExamples = "«Subir volumen»",
        legacyGetPath = "/volume_up"
    ),
    VOLUME_DOWN(
        actionId = "volume_down",
        displayName = "Bajar volumen",
        voiceExamples = "«Bajar volumen»",
        legacyGetPath = "/volume_down"
    ),
    PAUSE(
        actionId = "pause",
        displayName = "Pausar reproducción",
        voiceExamples = "«Pausar»",
        legacyGetPath = "/pause"
    ),
    PLAY(
        actionId = "play",
        displayName = "Reanudar reproducción",
        voiceExamples = "«Reproducir»",
        legacyGetPath = "/play"
    ),
    PLAY_PAUSE_TOGGLE(
        actionId = "toggle",
        displayName = "Alternar play/pausa",
        voiceExamples = "«Alternar reproducción»",
        legacyGetPath = "/toggle"
    ),
    MUTE(
        actionId = "mute",
        displayName = "Silenciar",
        voiceExamples = "«Silencio»",
        legacyGetPath = "/mute"
    ),
    FULLSCREEN(
        actionId = "fullscreen",
        displayName = "Pantalla completa",
        voiceExamples = "«Pantalla completa»",
        legacyGetPath = "/fullscreen"
    ),
    THEATER_MODE(
        actionId = "theater_mode",
        displayName = "Modo cine",
        voiceExamples = "«Modo cine»",
        legacyGetPath = "/theater_mode"
    ),
    CAPTIONS(
        actionId = "captions",
        displayName = "Subtítulos",
        voiceExamples = "«Subtítulos»",
        legacyGetPath = "/captions"
    ),
    NEXT_PLAYLIST(
        actionId = "next_playlist",
        displayName = "Siguiente lista (YouTube)",
        voiceExamples = "«Siguiente lista»",
        legacyGetPath = "/next_playlist"
    ),
    PREV_PLAYLIST(
        actionId = "prev_playlist",
        displayName = "Lista anterior (YouTube)",
        voiceExamples = "«Lista anterior»",
        legacyGetPath = "/prev_playlist"
    ),
    SPEED_UP(
        actionId = "speed_up",
        displayName = "Acelerar video",
        voiceExamples = "«Más rápido»",
        legacyGetPath = "/speed_up"
    ),
    SPEED_DOWN(
        actionId = "speed_down",
        displayName = "Desacelerar video",
        voiceExamples = "«Más lento»",
        legacyGetPath = "/speed_down"
    ),
    LIKE_VIDEO(
        actionId = "like_video",
        displayName = "Me gusta",
        voiceExamples = "«Me gusta»",
        legacyGetPath = "/like_video"
    ),
    SEEK_FORWARD(
        actionId = "seek_forward",
        displayName = "Adelantar (+10s)",
        voiceExamples = "«Adelantar»",
        legacyGetPath = "/seek_forward"
    ),
    SEEK_BACKWARD(
        actionId = "seek_backward",
        displayName = "Retroceder (-10s)",
        voiceExamples = "«Retroceder»",
        legacyGetPath = "/seek_backward"
    ),
    SCROLL_DOWN(
        actionId = "scroll_down",
        displayName = "Bajar página / Reel",
        voiceExamples = "«Bajar página»",
        legacyGetPath = "/scroll_down"
    ),
    SCROLL_UP(
        actionId = "scroll_up",
        displayName = "Subir página / Reel",
        voiceExamples = "«Subir página»",
        legacyGetPath = "/scroll_up"
    ),
    SEARCH(
        actionId = "search",
        displayName = "Buscar en navegador",
        voiceExamples = "«Buscar [tema]»",
        legacyGetPath = "/search"
    ),
    OPEN_YOUTUBE(
        actionId = "open_youtube",
        displayName = "Abrir YouTube",
        voiceExamples = "«Abrir YouTube»",
        legacyGetPath = "/open_youtube"
    ),
    OPEN_FACEBOOK(
        actionId = "open_facebook",
        displayName = "Abrir Facebook",
        voiceExamples = "«Abrir Facebook»",
        legacyGetPath = "/open_facebook"
    ),
    BROWSER_BACK(
        actionId = "browser_back",
        displayName = "Atrás en navegador",
        voiceExamples = "«Atrás navegador»",
        legacyGetPath = "/browser_back"
    ),
    RELOAD_PAGE(
        actionId = "reload_page",
        displayName = "Recargar página",
        voiceExamples = "«Recargar»",
        legacyGetPath = "/reload_page"
    ),
    CLOSE_TAB(
        actionId = "close_tab",
        displayName = "Cerrar pestaña",
        voiceExamples = "«Cerrar pestaña»",
        legacyGetPath = "/close_tab"
    ),
    STOP_LISTENING(
        actionId = "stop_listening",
        displayName = "Dejar de escuchar",
        voiceExamples = "«Dejar de escuchar»",
        legacyGetPath = "/stop_listening"
    );

    val isLocalOnly: Boolean
        get() = this == STOP_LISTENING

    companion object {
        fun fromActionId(actionId: String): RemoteCommand? =
            entries.firstOrNull { it.actionId.equals(actionId.trim(), ignoreCase = true) }
    }
}
