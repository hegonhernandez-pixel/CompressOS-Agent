package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.network.LocalServerUiState
import com.example.data.network.RegisteredServerRoute
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.HttpMethodMode
import com.example.domain.model.ProtocolPreset
import com.example.domain.model.RemoteSettings
import com.example.service.VoskModelState
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.MonoCodeStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: RemoteSettings,
    connectionStatus: ConnectionStatus,
    isTestingConnection: Boolean,
    voskModelState: VoskModelState,
    localServerState: LocalServerUiState,
    onSaveNetworkSettings: (ip: String, port: Int, token: String, customRoute: String) -> Unit,
    onUpdateSettings: ((RemoteSettings) -> RemoteSettings) -> Unit,
    onTestConnection: () -> Unit,
    onToggleKtorServer: () -> Unit,
    onScanLan24: () -> Unit,
    onSelectDiscoveredHost: (ip: String, port: Int) -> Unit,
    onDownloadVoskModel: () -> Unit,
    onImportVoskModel: (Uri) -> Unit,
    onRemoveVoskModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var ipInput by rememberSaveable { mutableStateOf(settings.hostIp) }
    var portInput by rememberSaveable { mutableStateOf(settings.port.toString()) }
    var tokenInput by rememberSaveable { mutableStateOf(settings.authToken) }
    var customRouteInput by rememberSaveable { mutableStateOf(settings.customRouteTemplate) }
    var savedToastVisible by remember { mutableStateOf(false) }
    var showReceiversGuide by rememberSaveable { mutableStateOf(false) }
    var showRoutesDialog by rememberSaveable { mutableStateOf(false) }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportVoskModel(uri)
        }
    }

    LaunchedEffect(settings.hostIp, settings.port, settings.authToken, settings.customRouteTemplate) {
        ipInput = settings.hostIp
        portInput = settings.port.toString()
        tokenInput = settings.authToken
        customRouteInput = settings.customRouteTemplate
    }

    if (showReceiversGuide) {
        ReceiverSetupDialog(onDismiss = { showReceiversGuide = false })
    }
    if (showRoutesDialog) {
        KtorRoutesDialog(
            routes = localServerState.registeredRoutes,
            onDismiss = { showRoutesDialog = false }
        )
    }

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
            Text(
                text = "Red y Servidor Local",
                style = MaterialTheme.typography.headlineSmall
            )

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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = ipInput,
                            onValueChange = {
                                ipInput = it
                                savedToastVisible = false
                            },
                            label = { Text("IP de tu computadora / TV") },
                            placeholder = { Text("192.168.1.100") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(2f)
                                .testTag("settings_ip_input")
                        )

                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { value ->
                                portInput = value.filter { it.isDigit() }.take(5)
                                savedToastVisible = false
                            },
                            label = { Text("Puerto") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_port_input")
                        )
                    }

                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = {
                            tokenInput = it
                            savedToastVisible = false
                        },
                        label = { Text("Token de seguridad (opcional)") },
                        placeholder = { Text("Déjalo vacío si tu servidor no usa token") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_token_input")
                    )

                    Text(
                        text = "Modalidad HTTP",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HttpMethodMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.httpMethodMode == mode,
                                onClick = {
                                    onUpdateSettings { it.copy(httpMethodMode = mode) }
                                },
                                label = { Text(mode.label) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("http_mode_${mode.id}")
                            )
                        }
                    }

                    Text(
                        text = "Compatibilidad de rutas HTTP",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProtocolPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.protocolPreset == preset,
                                onClick = {
                                    onUpdateSettings { it.copy(protocolPreset = preset) }
                                },
                                label = { Text(preset.label) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("protocol_preset_${preset.id}")
                            )
                        }
                    }

                    Text(
                        text = settings.protocolPreset.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (settings.protocolPreset == ProtocolPreset.CUSTOM) {
                        OutlinedTextField(
                            value = customRouteInput,
                            onValueChange = { customRouteInput = it },
                            label = { Text("Plantilla de ruta ({cmd})") },
                            placeholder = { Text("/cmd/{cmd}") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_custom_route_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val parsedPort = portInput.toIntOrNull()?.coerceIn(1, 65535) ?: 8899
                                onSaveNetworkSettings(
                                    ipInput.trim(),
                                    parsedPort,
                                    tokenInput.trim(),
                                    customRouteInput.ifBlank { "/cmd/{cmd}" }
                                )
                                savedToastVisible = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_save_button")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (savedToastVisible) "Guardado" else "Guardar")
                        }

                        OutlinedButton(
                            onClick = {
                                val parsedPort = portInput.toIntOrNull()?.coerceIn(1, 65535) ?: 8899
                                onSaveNetworkSettings(
                                    ipInput.trim(),
                                    parsedPort,
                                    tokenInput.trim(),
                                    customRouteInput.ifBlank { "/cmd/{cmd}" }
                                )
                                onTestConnection()
                            },
                            enabled = !isTestingConnection,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_test_connection_button")
                        ) {
                            Icon(Icons.Filled.NetworkCheck, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isTestingConnection) "Probando..." else "Probar 8899")
                        }
                    }

                    val statusFeedback = when (connectionStatus) {
                        is ConnectionStatus.Connected ->
                            "Conectado (${connectionStatus.latencyMs} ms) · ${connectionStatus.serverSummary}"
                        is ConnectionStatus.Error -> connectionStatus.message
                        ConnectionStatus.Connecting -> "Conectando a ${settings.baseUrl}..."
                        ConnectionStatus.WifiLost -> "WiFi desconectado"
                        ConnectionStatus.Disconnected -> "Aún no probado en esta sesión"
                    }
                    Text(
                        text = statusFeedback,
                        style = MonoCodeStyle,
                        color = if (connectionStatus is ConnectionStatus.Connected) {
                            EmeraldOk
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            // Local Ktor Server (Port 8899) & /24 Network Client/Route Detection
            Text(
                text = "Servidor Local Ktor y Detección /24",
                style = MaterialTheme.typography.headlineSmall
            )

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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (localServerState.isRunning) {
                                    "Ktor activo · http://${localServerState.localIpAddress}:${localServerState.port}"
                                } else {
                                    "Servidor Ktor detenido (puerto ${settings.port})"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (localServerState.isRunning) {
                                    EmeraldOk
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = "Subred ${localServerState.subnetCidr} · ${localServerState.registeredRoutes.size} rutas · ${localServerState.connectedClients.size} cliente(s) · ${localServerState.totalRequestsHandled} reqs",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    localServerState.lastError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onToggleKtorServer,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("toggle_ktor_server_button")
                        ) {
                            Icon(Icons.Filled.Router, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (localServerState.isRunning) "Detener Ktor" else "Iniciar Ktor :${settings.port}")
                        }

                        OutlinedButton(
                            onClick = onScanLan24,
                            enabled = !localServerState.isScanningNetwork,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_lan_24_button")
                        ) {
                            Icon(Icons.Filled.Radar, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (localServerState.isScanningNetwork) "Escaneando..." else "Escanear /24")
                        }
                    }

                    if (localServerState.isScanningNetwork) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (localServerState.discoveredHosts.isNotEmpty()) {
                        Text(
                            text = "Hosts detectados en ${localServerState.subnetCidr}:",
                            style = MaterialTheme.typography.titleMedium
                        )
                        localServerState.discoveredHosts.forEach { host ->
                            OutlinedButton(
                                onClick = { onSelectDiscoveredHost(host.ipAddress, host.port) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("discovered_host_${host.ipAddress}")
                            ) {
                                Icon(Icons.Filled.Hub, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${host.ipAddress}:${host.port} · ${host.deviceSummary} (${host.latencyMs}ms · ${host.detectedRoutes.size} rutas)",
                                    style = MonoCodeStyle
                                )
                            }
                        }
                    }

                    if (localServerState.connectedClients.isNotEmpty()) {
                        Text(
                            text = "Clientes conectados a Ktor:",
                            style = MaterialTheme.typography.titleMedium
                        )
                        localServerState.connectedClients.take(6).forEach { client ->
                            Text(
                                text = "• ${client.ipAddress} · ${client.lastRoute} (${client.platform}) · ${client.requestCount} reqs",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    TextButton(
                        onClick = { showRoutesDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("view_ktor_routes_button")
                    ) {
                        Text("Ver las ${localServerState.registeredRoutes.size} rutas Ktor disponibles")
                    }
                }
            }

            // Vosk Offline Model Management Card
            Text(
                text = "Motor Offline Vosk (Pantalla Bloqueada)",
                style = MaterialTheme.typography.headlineSmall
            )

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
                    val voskStatusText = when (voskModelState) {
                        is VoskModelState.Installed ->
                            "Modelo Vosk Español instalado (${voskModelState.sizeMb} MB). El servicio en segundo plano ejecutará Vosk localmente bajo WakeLock parcial."
                        is VoskModelState.Downloading -> voskModelState.label
                        is VoskModelState.Error -> "Error: ${voskModelState.message}"
                        VoskModelState.NotInstalled ->
                            "Sin modelo Vosk local instalado (usando respaldo del sistema es-MX). Descarga o importa vosk-model-small-es-0.42.zip para reconocimiento 100% offline con Vosk."
                    }

                    Text(
                        text = voskStatusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (voskModelState is VoskModelState.Installed) {
                            EmeraldOk
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )

                    if (voskModelState is VoskModelState.Downloading) {
                        LinearProgressIndicator(
                            progress = { (voskModelState.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onDownloadVoskModel,
                            enabled = voskModelState !is VoskModelState.Downloading,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("download_vosk_model_button")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (voskModelState is VoskModelState.Installed) {
                                    "Reinstalar Vosk"
                                } else {
                                    "Descargar Vosk ES"
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = { zipPickerLauncher.launch(arrayOf("application/zip", "*/*")) },
                            enabled = voskModelState !is VoskModelState.Downloading,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("import_vosk_zip_button")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importar ZIP")
                        }
                    }

                    if (voskModelState is VoskModelState.Installed) {
                        TextButton(
                            onClick = onRemoveVoskModel,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("remove_vosk_model_button")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Eliminar modelo Vosk local")
                        }
                    }
                }
            }

            Text(
                text = "Asistente Residente y WakeLock",
                style = MaterialTheme.typography.headlineSmall
            )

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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsToggleRow(
                        title = "Ejecución instantánea en parciales",
                        subtitle = "Dispara «siguiente» apenas se detecta, filtrando duplicados de esa frase.",
                        checked = settings.lowLatencyPartialEnabled,
                        tag = "toggle_partial_latency",
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(lowLatencyPartialEnabled = enabled) }
                        }
                    )
                    SettingsToggleRow(
                        title = "Priorizar Vosk / reconocimiento offline (es-MX)",
                        subtitle = "Usa Vosk local si el modelo está instalado; si no, usa el motor offline del sistema.",
                        checked = settings.preferOfflineSpeech,
                        tag = "toggle_prefer_offline",
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(preferOfflineSpeech = enabled) }
                        }
                    )
                    SettingsToggleRow(
                        title = "Mantener WakeLock parcial + WifiLock",
                        subtitle = "Mantiene el procesador y WiFi activos para Vosk con pantalla apagada o bloqueada.",
                        checked = settings.wakeLockEnabled,
                        tag = "toggle_wakelock",
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(wakeLockEnabled = enabled) }
                        }
                    )
                    SettingsToggleRow(
                        title = "Reconexión WiFi automática",
                        subtitle = "Valida el puerto ${settings.port} al recuperar la red local.",
                        checked = settings.autoReconnectWifi,
                        tag = "toggle_auto_reconnect",
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoReconnectWifi = enabled) }
                        }
                    )
                    SettingsToggleRow(
                        title = "Confirmación hablada local (TTS)",
                        subtitle = "Pronuncia brevemente el comando ejecutado.",
                        checked = settings.ttsConfirmEnabled,
                        tag = "toggle_tts_confirm",
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(ttsConfirmEnabled = enabled) }
                        }
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("battery_optimization_button")
                    ) {
                        Icon(Icons.Filled.BatteryChargingFull, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ajustar ahorro de batería (pantalla bloqueada)")
                    }

                    OutlinedButton(
                        onClick = { showReceiversGuide = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("receivers_guide_button")
                    ) {
                        Icon(Icons.Filled.Computer, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ver guía de receptores (Linux, Windows, Android TV)")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(tag)
        )
    }
}

@Composable
private fun ReceiverSetupDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receptores en puerto 8899") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "1. Linux Mint / Ubuntu / Debian:\nEjecuta receivers/pc-server/compresso_server.py con python3. Instala xdotool y playerctl para controlar Chrome, Firefox y Edge en YouTube y Facebook.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "2. Windows 10 y 11:\nEjecuta python compresso_server.py --port 8899. Usa SendInput nativo de Windows sin dependencias externas.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "3. Android TV / TV Box:\nInstala el módulo receivers/android-tv-receiver y habilita su Servicio de Accesibilidad en Ajustes > Accesibilidad.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Seguridad: mantén el servidor solo en tu red WiFi local o activa --token.",
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido")
            }
        }
    )
}

@Composable
private fun KtorRoutesDialog(
    routes: List<RegisteredServerRoute>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rutas Ktor activas (${routes.size})") },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(routes, key = { "${it.method}_${it.path}" }) { route ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${route.method} ${route.path}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${route.category} · ${route.description}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}
