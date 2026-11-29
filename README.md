# Compresso Voice Remote

Aplicación Android nativa (Kotlin + Jetpack Compose) con asistente de voz residente (`ForegroundService` de tipo `microphone`) en español de México (`es-MX`) para controlar YouTube, Facebook y navegador a través de red WiFi local en el puerto **8899**, incluso con el teléfono bloqueado.

## Estructura del proyecto

- `app/` — Aplicación Android nativa (`Compresso Voice`).
- `receivers/pc-server/` — Receptor HTTP local multiplataforma (`compresso_server.py` + `control.html`) para **Linux Mint / Linux** y **Windows 10/11**.
- `receivers/android-tv-receiver/` — Receptor independiente para **Android TV / TV Box** basado en `AccessibilityService` + servidor HTTP en puerto 8899.
- `.github/workflows/android-build.yml` — Flujo de GitHub Actions para compilar y publicar el APK descargable.
- `docs/COMPATIBILIDAD_Y_LIMITACIONES.md` — Matriz de compatibilidad real, pruebas de conectividad/voz/pantalla bloqueada y limitaciones conocidas.

## Instalación y compilación rápida

### 1. Compilar la app Android (APK)
En Android Studio o terminal con Gradle:
```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```
El APK quedará en `app/build/outputs/apk/debug/app-debug.apk`.

### 2. Ejecutar el receptor en tu computadora (puerto 8899)
**Linux Mint / Ubuntu / Debian:**
```bash
sudo apt install python3 xdotool playerctl pulseaudio-utils
python3 receivers/pc-server/compresso_server.py --port 8899
```
*(Con token opcional: `python3 receivers/pc-server/compresso_server.py --port 8899 --token MI_CLAVE`)*

**Windows 10 / 11:**
```powershell
python receivers\pc-server\compresso_server.py --port 8899
```
Asegúrate de permitir el puerto TCP `8899` únicamente en tu perfil de red privada/WiFi local.

### 3. Servidor local Ktor (puerto 8899) y escáner /24 integrado
Desde la pestaña **Ajustes** puedes:
- Iniciar el servidor local **Ktor CIO** directamente en el teléfono en el puerto `8899` (`LocalKtorServerService`), con más de **30 rutas HTTP** (`/cmd/{accion}`, `/youtube/{accion}`, `/facebook/{accion}`, `/command`, `/status`, `/routes`, `/clients`, `/poll` y panel web en `/`).
- Escanear automáticamente tu subred WiFi **/24** (`Escanear /24`) para descubrir clientes y receptores con el puerto `8899` abierto y listar sus rutas activas.

### 4. Uso con pantalla bloqueada (Vosk + WakeLock parcial)
1. Conecta tu teléfono y tu computadora a la misma red WiFi.
2. En **Ajustes**, ingresa o selecciona desde el escáner `/24` la IP local de tu computadora, puerto `8899`, y presiona **Probar 8899**.
3. Descarga o importa el modelo **Vosk Español** (`vosk-model-small-es-0.42.zip`) en **Ajustes** para reconocimiento 100% offline; mantén activo **WakeLock parcial + WifiLock**.
4. Opcional: desactiva la optimización de batería para *Compresso Voice* desde el acceso directo en **Ajustes**.
5. Presiona **Activar escucha continua**, concede el permiso de micrófono y bloquea el teléfono.
6. Di **«siguiente»**, **«pausar»**, **«reproducir»**, **«subir volumen 2 veces»** o **«siguiente en youtube»** para controlar la reproducción sin tocar el teléfono.

