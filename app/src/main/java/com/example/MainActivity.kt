package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ai.configureAppCheck
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.VoiceServiceStatus
import com.example.service.LocalKtorServerService
import com.example.service.VoiceAssistantService
import com.example.ui.MainViewModel
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.CommandsLogScreen
import com.example.ui.screens.ControlRemotoScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CompressoVoiceTheme
import kotlinx.coroutines.launch

const val ROUTE_REMOTE = "remote"
const val ROUTE_COMMANDS = "commands"
const val ROUTE_ASSISTANT = "assistant"
const val ROUTE_SETTINGS = "settings"

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val navDestinations = listOf(
    NavDestinationItem(
        route = ROUTE_REMOTE,
        label = "Control",
        selectedIcon = Icons.Filled.SettingsRemote,
        unselectedIcon = Icons.Outlined.SettingsRemote
    ),
    NavDestinationItem(
        route = ROUTE_COMMANDS,
        label = "Comandos",
        selectedIcon = Icons.Filled.FormatListBulleted,
        unselectedIcon = Icons.Outlined.FormatListBulleted
    ),
    NavDestinationItem(
        route = ROUTE_ASSISTANT,
        label = "Asistente",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome
    ),
    NavDestinationItem(
        route = ROUTE_SETTINGS,
        label = "Ajustes",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch intent before any UI, ViewModel, or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val container = (application as CompressoApp).container

        setContent {
            CompressoVoiceTheme(darkTheme = true) {
                val viewModel: MainViewModel = viewModel(
                    factory = MainViewModel.Factory(container)
                )
                CompressoVoiceAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun CompressoVoiceAppRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_REMOTE

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val isWifiConnected by viewModel.isWifiConnected.collectAsStateWithLifecycle()
    val logs by viewModel.commandLogs.collectAsStateWithLifecycle()
    val voskModelState by viewModel.voskModelState.collectAsStateWithLifecycle()
    val localServerState by viewModel.localServerState.collectAsStateWithLifecycle()
    val isTestingConnection by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val selectedAiMode by viewModel.selectedAiMode.collectAsStateWithLifecycle()
    val isAiLoading by viewModel.isAiLoading.collectAsStateWithLifecycle()
    val ttsNotice by viewModel.ttsNotice.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        if (micGranted) {
            VoiceAssistantService.start(context)
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "Se requiere permiso de micrófono para el asistente de voz."
                )
            }
        }
    }

    fun startOrStopVoiceService() {
        if (voiceState.isServiceRunning) {
            VoiceAssistantService.stop(context)
            return
        }

        val needed = buildList {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (needed.isEmpty()) {
            VoiceAssistantService.start(context)
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    fun pauseOrResumeVoiceService() {
        if (voiceState.status == VoiceServiceStatus.PAUSED) {
            VoiceAssistantService.resume(context)
        } else {
            VoiceAssistantService.pause(context)
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_REMOTE
                    ) {
                        composable(ROUTE_REMOTE) {
                            ControlRemotoScreen(
                                settings = settings,
                                voiceState = voiceState,
                                connectionStatus = connectionStatus,
                                isWifiConnected = isWifiConnected,
                                isTestingConnection = isTestingConnection,
                                onToggleListening = { startOrStopVoiceService() },
                                onPauseOrResume = { pauseOrResumeVoiceService() },
                                onSendCommand = { cmd, query ->
                                    viewModel.sendRemoteCommand(cmd, query)
                                },
                                onSelectPlatform = { platform ->
                                    viewModel.setTargetPlatform(platform)
                                },
                                onPingConnection = { viewModel.testConnection() }
                            )
                        }
                        composable(ROUTE_COMMANDS) {
                            CommandsLogScreen(
                                logs = logs,
                                onTestCommand = { cmd -> viewModel.sendRemoteCommand(cmd, null) },
                                onClearLogs = { viewModel.clearLogs() }
                            )
                        }
                        composable(ROUTE_ASSISTANT) {
                            AiAssistantScreen(
                                messages = chatMessages,
                                selectedMode = selectedAiMode,
                                isLoading = isAiLoading,
                                isCloudAiEnabled = viewModel.isCloudAiEnabled,
                                ttsNotice = ttsNotice,
                                onSelectMode = { mode -> viewModel.selectAiMode(mode) },
                                onSendMessage = { prompt -> viewModel.sendAiMessage(prompt) },
                                onSpeakMessage = { text -> viewModel.speakMessage(text) },
                                onDismissTtsNotice = { viewModel.dismissTtsNotice() },
                                onClearChat = { viewModel.clearAiChat() }
                            )
                        }
                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                connectionStatus = connectionStatus,
                                isTestingConnection = isTestingConnection,
                                voskModelState = voskModelState,
                                localServerState = localServerState,
                                onSaveNetworkSettings = { ip, port, token, customRoute ->
                                    viewModel.updateSettings {
                                        it.copy(
                                            hostIp = ip,
                                            port = port,
                                            authToken = token,
                                            customRouteTemplate = customRoute
                                        )
                                    }
                                },
                                onUpdateSettings = { transform -> viewModel.updateSettings(transform) },
                                onTestConnection = { viewModel.testConnection() },
                                onToggleKtorServer = {
                                    if (localServerState.isRunning) {
                                        LocalKtorServerService.stop(context)
                                    } else {
                                        LocalKtorServerService.start(context)
                                    }
                                },
                                onScanLan24 = { viewModel.scanLan24Network() },
                                onSelectDiscoveredHost = { ip, port ->
                                    viewModel.selectDiscoveredHost(ip, port)
                                },
                                onDownloadVoskModel = { viewModel.downloadVoskModel() },
                                onImportVoskModel = { uri -> viewModel.importVoskModel(uri) },
                                onRemoveVoskModel = { viewModel.removeVoskModel() }
                            )
                        }
                    }
                }
            }
        }
    }
}
