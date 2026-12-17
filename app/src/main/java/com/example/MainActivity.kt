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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WifiTethering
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.presentation.AureviaViewModel
import com.example.presentation.components.IncomingTransferApprovalDialog
import com.example.presentation.screens.DiscoverAndQrScreen
import com.example.presentation.screens.HistoryScreen
import com.example.presentation.screens.HomeScreen
import com.example.presentation.screens.SendFilesScreen
import com.example.presentation.screens.SettingsScreen
import com.example.ui.theme.AureviaShareTheme

object AureviaRoutes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val SEND = "send"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val navItems = listOf(
    NavDestinationItem(AureviaRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    NavDestinationItem(AureviaRoutes.DISCOVER, "Discover", Icons.Filled.WifiTethering, Icons.Outlined.WifiTethering),
    NavDestinationItem(AureviaRoutes.SEND, "Send", Icons.Filled.ArrowUpward, Icons.Outlined.ArrowUpward),
    NavDestinationItem(AureviaRoutes.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History),
    NavDestinationItem(AureviaRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: AureviaViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            AureviaShareTheme(appearanceMode = settings.appearanceMode) {
                AureviaRootApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun AureviaRootApp(viewModel: AureviaViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val peers by viewModel.peers.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val activeTransfers by viewModel.activeTransfers.collectAsStateWithLifecycle()
    val incomingRequests by viewModel.incomingRequests.collectAsStateWithLifecycle()
    val isReceivingServerRunning by viewModel.isReceivingServerRunning.collectAsStateWithLifecycle()
    val listeningPort by viewModel.listeningPort.collectAsStateWithLifecycle()
    val allHistory by viewModel.allHistory.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val selectedFiles by viewModel.selectedFiles.collectAsStateWithLifecycle()
    val filteredFiles by viewModel.filteredSelectedFiles.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    val pairedTarget by viewModel.pairedTarget.collectAsStateWithLifecycle()
    val activeQrPayload by viewModel.activeQrPayload.collectAsStateWithLifecycle()

    var discoverInitialTab by remember { mutableIntStateOf(0) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.transferNotificationsEnabled) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AureviaRoutes.HOME

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    incomingRequests.firstOrNull()?.let { pendingRequest ->
        IncomingTransferApprovalDialog(
            request = pendingRequest,
            onAccept = { trust -> viewModel.respondToIncomingRequest(pendingRequest.sessionId, true, trust) },
            onDecline = { viewModel.respondToIncomingRequest(pendingRequest.sessionId, false, false) }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (item.route == AureviaRoutes.DISCOVER) discoverInitialTab = 0
                                    navigateTopLevel(item.route)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${item.route}")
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
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (item.route == AureviaRoutes.DISCOVER) discoverInitialTab = 0
                                    navigateTopLevel(item.route)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("rail_${item.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AureviaRoutes.HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AureviaRoutes.HOME) {
                        HomeScreen(
                            settings = settings,
                            connectionStatus = connectionStatus,
                            pairedTarget = pairedTarget,
                            peers = peers,
                            activeTransfers = activeTransfers,
                            recentHistory = recentHistory,
                            isReceivingServerRunning = isReceivingServerRunning,
                            listeningPort = listeningPort,
                            onSendFilesClick = { navigateTopLevel(AureviaRoutes.SEND) },
                            onReceiveFilesClick = {
                                ensureNotificationPermissionIfNeeded()
                                viewModel.startReceiveMode()
                                discoverInitialTab = 1
                                navigateTopLevel(AureviaRoutes.DISCOVER)
                            },
                            onStopReceiveClick = { viewModel.stopReceiveMode() },
                            onOpenQrPairing = {
                                discoverInitialTab = 2
                                navigateTopLevel(AureviaRoutes.DISCOVER)
                            },
                            onOpenDiscover = {
                                discoverInitialTab = 0
                                navigateTopLevel(AureviaRoutes.DISCOVER)
                            },
                            onConnectPeer = { viewModel.connectToPeer(it) },
                            onDisconnectPeer = { viewModel.disconnectPeer() },
                            onPauseTransfer = { viewModel.pauseTransfer(it) },
                            onRetryTransfer = { viewModel.retryTransfer(it) },
                            onCancelTransfer = { viewModel.cancelTransfer(it) },
                            onOpenHistory = { navigateTopLevel(AureviaRoutes.HISTORY) }
                        )
                    }

                    composable(AureviaRoutes.DISCOVER) {
                        DiscoverAndQrScreen(
                            initialTab = discoverInitialTab,
                            connectionStatus = connectionStatus,
                            peers = peers,
                            pairedTarget = pairedTarget,
                            activeQrPayload = activeQrPayload,
                            isReceivingServerRunning = isReceivingServerRunning,
                            listeningPort = listeningPort,
                            encodeQrString = viewModel::encodeQrString,
                            onStartDiscovery = { viewModel.startPeerDiscovery() },
                            onStopDiscovery = { viewModel.stopPeerDiscovery() },
                            onConnectPeer = { viewModel.connectToPeer(it) },
                            onDisconnectPeer = { viewModel.disconnectPeer() },
                            onRefreshQrPayload = {
                                ensureNotificationPermissionIfNeeded()
                                viewModel.refreshQrPairingPayload()
                            },
                            onQrScanned = { raw ->
                                val ok = viewModel.handleScannedQr(raw)
                                if (ok && selectedFiles.isNotEmpty()) {
                                    navigateTopLevel(AureviaRoutes.SEND)
                                }
                                ok
                            },
                            onManualTarget = { ip, port -> viewModel.setManualTarget(ip, port) }
                        )
                    }

                    composable(AureviaRoutes.SEND) {
                        SendFilesScreen(
                            selectedFiles = selectedFiles,
                            filteredFiles = filteredFiles,
                            selectedCategory = selectedCategory,
                            pairedTarget = pairedTarget,
                            connectionStatus = connectionStatus,
                            onAddFiles = { viewModel.addFilesFromUris(it) },
                            onAddFolder = { viewModel.addFolderFromTreeUri(it) },
                            onRemoveFile = { viewModel.removeSelectedFile(it) },
                            onClearFiles = { viewModel.clearSelectedFiles() },
                            onSelectCategory = { viewModel.setCategoryFilter(it) },
                            onOpenDiscoverOrQr = {
                                discoverInitialTab = 2
                                navigateTopLevel(AureviaRoutes.DISCOVER)
                            },
                            onSendNow = {
                                ensureNotificationPermissionIfNeeded()
                                if (viewModel.startSendingSelectedFiles()) {
                                    navigateTopLevel(AureviaRoutes.HOME)
                                }
                            }
                        )
                    }

                    composable(AureviaRoutes.HISTORY) {
                        HistoryScreen(
                            history = allHistory,
                            onDeleteRecord = { viewModel.deleteHistoryItem(it) },
                            onClearHistory = { viewModel.clearHistory() }
                        )
                    }

                    composable(AureviaRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            onUpdateDeviceName = { viewModel.updateDeviceName(it) },
                            onUpdateDownloadDestination = { viewModel.updateDownloadDestination(it) },
                            onUpdateAppearance = { viewModel.updateAppearanceMode(it) },
                            onUpdateAutoAccept = { viewModel.updateAutoAcceptTrusted(it) },
                            onUpdateNotifications = { viewModel.updateTransferNotifications(it) },
                            onUpdateMaxConcurrency = { viewModel.updateMaxConcurrency(it) },
                            onRemoveTrustedDevice = { viewModel.removeTrustedDevice(it) }
                        )
                    }
                }
            }
        }
    }
}
