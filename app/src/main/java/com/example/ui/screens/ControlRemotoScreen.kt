package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.RemoteCommand
import com.example.domain.model.RemoteSettings
import com.example.domain.model.TargetPlatform
import com.example.domain.model.VoiceAssistantUiState
import com.example.domain.model.VoiceServiceStatus
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlRemotoScreen(
    settings: RemoteSettings,
    voiceState: VoiceAssistantUiState,
    connectionStatus: ConnectionStatus,
    isWifiConnected: Boolean,
    isTestingConnection: Boolean,
    onToggleListening: () -> Unit,
    onPauseOrResume: () -> Unit,
    onSendCommand: (RemoteCommand, String?) -> Unit,
    onSelectPlatform: (TargetPlatform) -> Unit,
    onPingConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ConnectionStatusHeader(
                settings = settings,
                connectionStatus = connectionStatus,
                isWifiConnected = isWifiConnected,
                isTesting = isTestingConnection,
                onPingConnection = onPingConnection
            )

            VoiceAssistantHeroCard(
                voiceState = voiceState,
                settings = settings,
                onToggleListening = onToggleListening,
                onPauseOrResume = onPauseOrResume
            )

            // Target Platform selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Receptor / Plataforma activa",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TargetPlatform.entries.forEach { platform ->
                        FilterChip(
                            selected = settings.targetPlatform == platform,
                            onClick = { onSelectPlatform(platform) },
                            label = { Text(platform.label) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("platform_chip_${platform.id}")
                        )
                    }
                }
            }

            // Classic Remote Control Deck (compatible with control.html layout)
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Control Multimedia",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Puerto ${settings.port}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Primary transport: Anterior | Play/Pause | Siguiente
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteActionButton(
                            label = "Anterior",
                            icon = Icons.Filled.SkipPrevious,
                            onClick = { onSendCommand(RemoteCommand.PREVIOUS, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_previous")
                        )
                        RemoteActionButton(
                            label = "Reproducir",
                            icon = Icons.Filled.PlayArrow,
                            isPrimary = true,
                            onClick = { onSendCommand(RemoteCommand.PLAY, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_play")
                        )
                        RemoteActionButton(
                            label = "Pausar",
                            icon = Icons.Filled.Pause,
                            onClick = { onSendCommand(RemoteCommand.PAUSE, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_pause")
                        )
                        RemoteActionButton(
                            label = "Siguiente",
                            icon = Icons.Filled.SkipNext,
                            isPrimary = true,
                            onClick = { onSendCommand(RemoteCommand.NEXT, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_next")
                        )
                    }

                    // Volume row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteActionButton(
                            label = "Bajar Vol.",
                            icon = Icons.AutoMirrored.Filled.VolumeDown,
                            onClick = { onSendCommand(RemoteCommand.VOLUME_DOWN, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_volume_down")
                        )
                        RemoteActionButton(
                            label = "Silencio",
                            icon = Icons.AutoMirrored.Filled.VolumeOff,
                            isAlert = true,
                            onClick = { onSendCommand(RemoteCommand.MUTE, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_mute")
                        )
                        RemoteActionButton(
                            label = "Subir Vol.",
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            onClick = { onSendCommand(RemoteCommand.VOLUME_UP, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_volume_up")
                        )
                    }

                    // Fullscreen, Next Playlist, Seek
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteActionButton(
                            label = "Pantalla Comp.",
                            icon = Icons.Filled.Fullscreen,
                            onClick = { onSendCommand(RemoteCommand.FULLSCREEN, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_fullscreen")
                        )
                        RemoteActionButton(
                            label = "Sig. Lista",
                            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                            onClick = { onSendCommand(RemoteCommand.NEXT_PLAYLIST, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_next_playlist")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteActionButton(
                            label = "-10 seg",
                            icon = Icons.Filled.FastRewind,
                            onClick = { onSendCommand(RemoteCommand.SEEK_BACKWARD, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_seek_back")
                        )
                        RemoteActionButton(
                            label = "+10 seg",
                            icon = Icons.Filled.FastForward,
                            onClick = { onSendCommand(RemoteCommand.SEEK_FORWARD, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_seek_forward")
                        )
                        RemoteActionButton(
                            label = "Atrás Nav.",
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            onClick = { onSendCommand(RemoteCommand.BROWSER_BACK, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_browser_back")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteActionButton(
                            label = "Modo Cine",
                            icon = Icons.Filled.LiveTv,
                            onClick = { onSendCommand(RemoteCommand.THEATER_MODE, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_theater_mode")
                        )
                        RemoteActionButton(
                            label = "Subtítulos",
                            icon = Icons.Filled.ClosedCaption,
                            onClick = { onSendCommand(RemoteCommand.CAPTIONS, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_captions")
                        )
                        RemoteActionButton(
                            label = "Me Gusta",
                            icon = Icons.Filled.ThumbUp,
                            onClick = { onSendCommand(RemoteCommand.LIKE_VIDEO, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_like_video")
                        )
                    }
                }
            }

            // Quick Browser & Platform Shortcuts Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Búsqueda y Navegador",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Buscar video o tema en PC...") },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = null)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchQuery.isNotBlank()) {
                                        onSendCommand(RemoteCommand.SEARCH, searchQuery.trim())
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_search_input")
                        )

                        FilledTonalButton(
                            onClick = {
                                if (searchQuery.isNotBlank()) {
                                    onSendCommand(RemoteCommand.SEARCH, searchQuery.trim())
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("browser_search_send")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Enviar búsqueda"
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSendCommand(RemoteCommand.OPEN_YOUTUBE, null) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_open_youtube")
                        ) {
                            Text("Abrir YouTube")
                        }
                        OutlinedButton(
                            onClick = { onSendCommand(RemoteCommand.OPEN_FACEBOOK, null) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_open_facebook")
                        ) {
                            Text("Abrir Facebook")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ConnectionStatusHeader(
    settings: RemoteSettings,
    connectionStatus: ConnectionStatus,
    isWifiConnected: Boolean,
    isTesting: Boolean,
    onPingConnection: () -> Unit
) {
    val (dotColor, statusTitle) = when {
        !isWifiConnected -> AmberWarn to "Sin WiFi local"
        connectionStatus is ConnectionStatus.Connected ->
            EmeraldOk to "Conectado · ${connectionStatus.latencyMs} ms"
        connectionStatus is ConnectionStatus.Connecting || isTesting ->
            MaterialTheme.colorScheme.primary to "Probando enlace..."
        connectionStatus is ConnectionStatus.Error ->
            MaterialTheme.colorScheme.error to connectionStatus.message
        else -> MaterialTheme.colorScheme.onSurfaceVariant to "Listo para conectar"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isWifiConnected) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                        contentDescription = statusTitle,
                        tint = dotColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${settings.hostIp}:${settings.port}",
                        style = MonoCodeStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = dotColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onPingConnection,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("ping_connection_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Probar conexión con el servidor",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun VoiceAssistantHeroCard(
    voiceState: VoiceAssistantUiState,
    settings: RemoteSettings,
    onToggleListening: () -> Unit,
    onPauseOrResume: () -> Unit
) {
    val isListening = voiceState.status == VoiceServiceStatus.LISTENING
    val isPaused = voiceState.status == VoiceServiceStatus.PAUSED
    val isRunning = voiceState.isServiceRunning

    val transition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.12f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val buttonColor by animateColorAsState(
        targetValue = if (isRunning) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        },
        label = "micButtonColor"
    )

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            width = if (isListening) 1.5.dp else 1.dp,
            color = if (isListening) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            }
        )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_remote_hero),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(if (isListening) 0.30f else 0.16f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (voiceState.status) {
                                VoiceServiceStatus.LISTENING -> "Escucha activa (${settings.languageTag})"
                                VoiceServiceStatus.PAUSED -> "Asistente en pausa"
                                VoiceServiceStatus.RECONNECTING -> "Reconectando WiFi..."
                                VoiceServiceStatus.ERROR -> "Atención requerida"
                                VoiceServiceStatus.IDLE -> "Asistente en espera"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isListening) {
                                "Bloquea el teléfono y di «siguiente», «pausar» o «subir volumen»"
                            } else {
                                "Actívalo una vez; funcionará incluso con la pantalla bloqueada"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(
                                if (isListening) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isListening -> Icons.Filled.GraphicEq
                                isPaused -> Icons.Filled.MicOff
                                else -> Icons.Filled.Mic
                            },
                            contentDescription = stringResource(R.string.cd_mic_toggle),
                            tint = if (isListening) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Readiness chips (Screen-off WakeLock + Offline Speech)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadgePill(
                        icon = Icons.Filled.Lock,
                        text = if (voiceState.isWakeLockHeld) "Pantalla bloqueada OK" else "Modo reposo"
                    )
                    StatusBadgePill(
                        icon = Icons.Filled.Mic,
                        text = if (voiceState.isOfflineEngineActive) "Motor local en dispositivo" else "Preferencia offline"
                    )
                }

                // Live transcript & error banner
                if (voiceState.lastPartialTranscript.isNotBlank() || voiceState.lastMatchedCommand != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (voiceState.lastPartialTranscript.isNotBlank()) {
                                Text(
                                    text = "Escuchado: «${voiceState.lastPartialTranscript}»",
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            voiceState.lastMatchedCommand?.let { cmd ->
                                Text(
                                    text = "Última acción: ${cmd.displayName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                voiceState.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onToggleListening,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = buttonColor,
                            contentColor = if (isRunning) Color.White else MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("toggle_voice_service_button")
                    ) {
                        Icon(
                            imageVector = if (isRunning) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isRunning) "Detener asistente" else "Activar escucha continua",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (isRunning) {
                        FilledTonalButton(
                            onClick = onPauseOrResume,
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("pause_resume_voice_button")
                        ) {
                            Text(if (isPaused) "Reactivar" else "Pausar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadgePill(
    icon: ImageVector,
    text: String
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RemoteActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    isAlert: Boolean = false
) {
    val containerColor = when {
        isPrimary -> MaterialTheme.colorScheme.primaryContainer
        isAlert -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        isPrimary -> MaterialTheme.colorScheme.onPrimaryContainer
        isAlert -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Button(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 66.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
