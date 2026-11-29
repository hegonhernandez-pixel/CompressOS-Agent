# Compatibilidad Real, Pruebas y Limitaciones

## 1. Matriz de comandos y compatibilidad

| Comando de voz (`es-MX`) | Ruta HTTP (`GET` / `POST`) | YouTube (Chrome/Firefox/Edge) | Facebook Watch/Reels | Android TV |
|---|---|---|---|---|
| `siguiente` / `otro` | `/cmd/next` · `{"command":"next"}` | `Shift + N` | `Flecha Abajo` | `KEYCODE_MEDIA_NEXT` + Swipe |
| `anterior` / `atrás` | `/cmd/previous` · `{"command":"previous"}` | `Shift + P` | `Flecha Arriba` | `KEYCODE_MEDIA_PREVIOUS` + Swipe |
| `subir volumen` | `/cmd/volume_up` | `pactl +5%` / `VK_VOLUME_UP` | `pactl +5%` / `VK_VOLUME_UP` | `AudioManager.ADJUST_RAISE` |
| `bajar volumen` | `/cmd/volume_down` | `pactl -5%` / `VK_VOLUME_DOWN` | `pactl -5%` / `VK_VOLUME_DOWN` | `AudioManager.ADJUST_LOWER` |
| `pausar` | `/cmd/pause` | `K` / `Space` | `Space` | `KEYCODE_MEDIA_PAUSE` |
| `reproducir` | `/cmd/play` | `K` / `Space` | `Space` | `KEYCODE_MEDIA_PLAY` |
| `silencio` | `/cmd/mute` | `M` / `pactl toggle` | `M` / `VK_VOLUME_MUTE` | `ADJUST_TOGGLE_MUTE` |
| `pantalla completa` | `/cmd/fullscreen` | `F` | `F` | N/A |
| `siguiente lista` | `/cmd/next_playlist` | `Shift + N` | `Down` | `KEYCODE_MEDIA_NEXT` |
| `dejar de escuchar` | Local (detiene servicio) | Detiene micrófono | Detiene micrófono | Detiene micrófono |

## 2. Prevención de duplicados y repetición intencional

- `CommandDeduplicator` asigna un identificador a cada turno de reconocimiento (`utteranceId`).
- Si un resultado parcial dispara `siguiente` inmediatamente (`lowLatencyPartialEnabled = true`), las repeticiones parciales y el resultado final del mismo turno se suprimen.
- En el instante en que inicia la siguiente frase, el estado se reinicia por completo, permitiendo decir «siguiente» varias veces seguidas intencionalmente.

## 3. Pruebas automatizadas incluidas

Ejecutar con:
```bash
gradle :app:testDebugUnitTest
```
- `VoiceCommandParserTest` y `VoiceCommandAnalysisEngineTest`: validan transcripciones JSON/parciales de Vosk, normalización de acentos, multiplicadores (`2..5 veces`), contexto (`/youtube/...`, `/facebook/...`) y traducción de comandos `es-MX`.
- `CommandDeduplicatorTest`: valida supresión de ráfagas parciales/finales y repetición intencional consecutiva (incluyendo flujo continuo Vosk).
- `KtorLocalServerTest`: inicia el servidor `KtorLocalServer` real en un puerto libre y valida `/status`, `/routes`, `/cmd/pause`, `/youtube/next`, `/facebook/scroll_down`, `POST /command`, `/clients`, `/poll` y autorización Bearer.
- `RemoteCommandClientTest`: levanta un servidor HTTP local real (`HttpServer`) y valida `GET /status`, `GET /cmd/next`, `POST /command` JSON y cabeceras `Authorization: Bearer`.
- `ExampleRobolectricTest`: verifica la interfaz Jetpack Compose y los ciclos de inicio, pausa y detención de `VoiceAssistantService`.

## 4. Limitaciones reales conocidas

1. **Enfoque de ventana en PC**: en Linux/Windows, los atajos de teclado (`Shift+N`, `F`, `Space`, `T`, `C`, `L`) actúan sobre la ventana del navegador que tenga el foco activo; el volumen del sistema (`pactl` / `VK_VOLUME_*`) funciona de forma global.
2. **Wayland puro en Linux**: `xdotool` funciona de manera nativa en X11 y XWayland; en sesiones Wayland estrictas (GNOME/Mutter sin XWayland) puede requerir `ydotool` o `playerctl` (MPRIS).
3. **Reconocimiento sin Internet con pantalla bloqueada**: para operación continua totalmente offline con `PowerManager.PARTIAL_WAKE_LOCK`, descarga o importa el modelo `vosk-model-small-es-0.42` desde **Ajustes** (de lo contrario se utiliza el motor `SpeechRecognizer` del sistema).
4. **Ahorro de batería de fabricantes (MIUI/OneUI/ColorOS)**: algunos teléfonos restringen servicios en segundo plano tras bloquear la pantalla si no se desactiva la optimización de batería para *Compresso Voice*.
5. **Asistente Gemini con Firebase AI Logic**: el chat IA en la pestaña **Asistente** utiliza Gemini real a través de Firebase AI Logic + App Check; requiere conexión a Internet únicamente para consultas a Gemini, mientras que Vosk y el servidor local Ktor `8899` operan 100% en la red WiFi local.

