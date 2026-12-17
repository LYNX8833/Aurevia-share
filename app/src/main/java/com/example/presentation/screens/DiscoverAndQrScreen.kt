package com.example.presentation.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.ConnectionState
import com.example.domain.model.ConnectionStatusInfo
import com.example.domain.model.PeerAvailability
import com.example.domain.model.PeerDevice
import com.example.domain.model.QrPairingPayload
import com.example.networking.TcpProtocol
import com.example.presentation.PairedTarget
import com.example.presentation.QrCodeHelper
import com.example.presentation.components.ConnectionTelemetryCard
import com.example.presentation.components.SectionHeader
import com.example.presentation.components.StatusBadge
import com.example.ui.theme.AureviaSuccess
import com.example.ui.theme.AureviaWarning
import com.google.zxing.MultiFormatReader
import java.util.concurrent.Executors

@Composable
fun DiscoverAndQrScreen(
    initialTab: Int = 0,
    connectionStatus: ConnectionStatusInfo,
    peers: List<PeerDevice>,
    pairedTarget: PairedTarget?,
    activeQrPayload: QrPairingPayload?,
    isReceivingServerRunning: Boolean,
    listeningPort: Int,
    encodeQrString: (QrPairingPayload) -> String,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onDisconnectPeer: () -> Unit,
    onRefreshQrPayload: () -> Unit,
    onQrScanned: (String) -> Boolean,
    onManualTarget: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    val requiredWifiPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    var hasWifiPerm by remember {
        mutableStateOf(
            requiredWifiPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val wifiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasWifiPerm = result.values.all { it }
        if (hasWifiPerm) onStartDiscovery()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeader(
                title = "Discover & Pair",
                subtitle = "Wi-Fi Direct P2P or encrypted QR session handshake"
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val tabs = listOf("Nearby P2P", "Show QR", "Scan QR")
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = {
                            selectedTab = idx
                            if (idx == 1 && activeQrPayload == null) {
                                onRefreshQrPayload()
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.testTag("discover_tab_$idx")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }

        when (selectedTab) {
            0 -> NearbyPeersTab(
                hasPermission = hasWifiPerm,
                connectionStatus = connectionStatus,
                peers = peers,
                pairedTarget = pairedTarget,
                isReceivingServerRunning = isReceivingServerRunning,
                listeningPort = listeningPort,
                onRequestPermAndScan = {
                    if (hasWifiPerm) onStartDiscovery() else wifiPermLauncher.launch(requiredWifiPermissions)
                },
                onStopDiscovery = onStopDiscovery,
                onConnectPeer = onConnectPeer,
                onDisconnectPeer = onDisconnectPeer,
                onManualTarget = onManualTarget
            )

            1 -> ShowQrTab(
                payload = activeQrPayload,
                encodeQrString = encodeQrString,
                onRefresh = onRefreshQrPayload
            )

            else -> ScanQrTab(
                onQrScanned = onQrScanned
            )
        }
    }
}

@Composable
private fun NearbyPeersTab(
    hasPermission: Boolean,
    connectionStatus: ConnectionStatusInfo,
    peers: List<PeerDevice>,
    pairedTarget: PairedTarget?,
    isReceivingServerRunning: Boolean,
    listeningPort: Int,
    onRequestPermAndScan: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onDisconnectPeer: () -> Unit,
    onManualTarget: (String, Int) -> Unit
) {
    val isDiscovering = connectionStatus.state == ConnectionState.DISCOVERING
    var manualIp by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf(TcpProtocol.DEFAULT_PORT.toString()) }

    val pulse = rememberInfiniteTransition(label = "radarPulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ConnectionTelemetryCard(
                connectionStatus = connectionStatus,
                pairedTarget = pairedTarget,
                isReceivingServerRunning = isReceivingServerRunning,
                listeningPort = listeningPort,
                onDisconnect = onDisconnectPeer
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = if (isDiscovering) onStopDiscovery else onRequestPermAndScan,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("wifi_direct_scan_button")
                ) {
                    Icon(
                        imageVector = if (isDiscovering) Icons.Default.Stop else Icons.Default.Radar,
                        contentDescription = if (isDiscovering) "Stop discovery" else "Scan nearby",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            !hasPermission -> "Grant Wi-Fi Permission & Scan"
                            isDiscovering -> "Stop Scanning"
                            else -> "Scan Nearby Devices"
                        }
                    )
                }
            }
        }

        if (isDiscovering) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = pulseAlpha)),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WifiTethering,
                            contentDescription = "Scanning",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = pulseAlpha)
                        )
                        Text(
                            text = "Listening for Wi-Fi Direct peers on nearby devices...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        if (peers.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No Wi-Fi Direct peers detected yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Ensure Wi-Fi is enabled on both Android devices and Aurevia Share is open on the receiving device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(peers, key = { it.deviceAddress }) { peer ->
                val color = when (peer.availability) {
                    PeerAvailability.CONNECTED -> AureviaSuccess
                    PeerAvailability.AVAILABLE -> MaterialTheme.colorScheme.primary
                    PeerAvailability.INVITED -> AureviaWarning
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("peer_card_${peer.deviceAddress}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Devices,
                                contentDescription = peer.deviceName,
                                tint = color,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peer.deviceName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = peer.deviceAddress,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusBadge(label = peer.availability.label, accentColor = color)
                            }
                        }
                        if (peer.availability == PeerAvailability.CONNECTED) {
                            OutlinedButton(onClick = onDisconnectPeer) {
                                Text("Disconnect")
                            }
                        } else {
                            Button(
                                onClick = { onConnectPeer(peer.deviceAddress) },
                                enabled = peer.availability == PeerAvailability.AVAILABLE
                            ) {
                                Text("Connect")
                            }
                        }
                    }
                }
            }
        }

        // Direct IP Fallback for Advanced / Dual-LAN Testing
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Direct Socket Pair (Manual IP)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "When both devices share a Wi-Fi Direct group or local hotspot, enter the receiver's IP shown on its QR tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualIp,
                            onValueChange = { manualIp = it },
                            label = { Text("Receiver IP") },
                            placeholder = { Text("192.168.49.1") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.6f)
                                .testTag("manual_ip_input")
                        )
                        OutlinedTextField(
                            value = manualPort,
                            onValueChange = { manualPort = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val port = manualPort.toIntOrNull() ?: TcpProtocol.DEFAULT_PORT
                            onManualTarget(manualIp, port)
                        },
                        enabled = manualIp.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("manual_connect_button")
                    ) {
                        Text("Set Target Peer")
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowQrTab(
    payload: QrPairingPayload?,
    encodeQrString: (QrPairingPayload) -> String,
    onRefresh: () -> Unit
) {
    LaunchedEffect(Unit) {
        if (payload == null) onRefresh()
    }

    val qrBitmap: Bitmap? = remember(payload) {
        payload?.let { QrCodeHelper.generateQrBitmap(encodeQrString(it)) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = "Session QR Code",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Encrypted Session QR",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    if (qrBitmap != null) {
                        Surface(
                            color = Color.White,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .size(240.dp)
                                .padding(4.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Aurevia Share Pairing QR Code",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp)
                            )
                        }
                    }

                    if (payload != null) {
                        Text(
                            text = "${payload.deviceName}  •  ${payload.hostIp}:${payload.port}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Token ${payload.sessionToken.take(12)}… (valid 10 min)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = onRefresh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("refresh_qr_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Rotate token",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Rotate Session Token & QR")
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanQrTab(
    onQrScanned: (String) -> Boolean
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var pairedSuccess by remember { mutableStateOf(false) }

    if (!hasCameraPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Camera required",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Camera Permission Needed",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Grant camera access to scan the receiving device's Aurevia QR code.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("grant_camera_button")
                    ) {
                        Text("Enable Camera Scanner")
                    }
                }
            }
        }
        return
    }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember { MultiFormatReader() }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.medium)
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { imageAnalysis ->
                                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                    if (!pairedSuccess) {
                                        val decoded = QrCodeHelper.decodeFromImageProxy(imageProxy, reader)
                                        if (!decoded.isNullOrBlank()) {
                                            previewView.post {
                                                if (!pairedSuccess && onQrScanned(decoded)) {
                                                    pairedSuccess = true
                                                }
                                            }
                                        }
                                    }
                                    imageProxy.close()
                                }
                            }
                        runCatching {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            // Precision viewfinder frame
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(210.dp)
                    .background(Color.Transparent)
                    .padding(2.dp)
            ) {
                Surface(
                    color = Color.Transparent,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxSize()
                ) {}
            }
        }

        Text(
            text = if (pairedSuccess) {
                "QR Paired! Switch to Send to transfer files."
            } else {
                "Point camera at the receiver's Aurevia QR code"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (pairedSuccess) AureviaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
