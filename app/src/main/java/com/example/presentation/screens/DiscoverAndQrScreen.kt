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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.ConnectionState
import com.example.domain.model.ConnectionStatusInfo
import com.example.domain.model.PeerAvailability
import com.example.domain.model.PeerDevice
import com.example.domain.model.QrPairingPayload
import com.example.networking.TcpProtocol
import com.example.presentation.PairedTarget
import com.example.presentation.QrCodeHelper
import com.example.presentation.components.ConnectionTelemetryStrip
import com.example.presentation.components.RadarPulseVisualizer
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
                title = "Radar & QR Pair",
                subtitle = "Discover nearby Wi-Fi Direct peers or exchange session tokens"
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val tabs = listOf("Radar P2P", "Show QR", "Scan QR")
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
                    if (hasWifiPerm) {
                        onStartDiscovery()
                    } else {
                        runCatching { wifiPermLauncher.launch(requiredWifiPermissions) }
                    }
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            RadarPulseVisualizer(
                isScanning = isDiscovering,
                peers = peers,
                onPeerClick = { peer ->
                    if (peer.availability == PeerAvailability.AVAILABLE) {
                        onConnectPeer(peer.deviceAddress)
                    }
                }
            )
        }

        item {
            Button(
                onClick = if (isDiscovering) onStopDiscovery else onRequestPermAndScan,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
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
                        isDiscovering -> "Stop Radar Scan"
                        else -> "Scan Nearby Devices"
                    }
                )
            }
        }

        item {
            ConnectionTelemetryStrip(
                connectionStatus = connectionStatus,
                pairedTarget = pairedTarget,
                isReceivingServerRunning = isReceivingServerRunning,
                listeningPort = listeningPort,
                onDisconnect = onDisconnectPeer
            )
        }

        if (peers.isNotEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        peers.forEachIndexed { idx, peer ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                            val color = when (peer.availability) {
                                PeerAvailability.CONNECTED -> AureviaSuccess
                                PeerAvailability.AVAILABLE -> MaterialTheme.colorScheme.primary
                                PeerAvailability.INVITED -> AureviaWarning
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                                    .testTag("peer_card_${peer.deviceAddress}"),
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
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peer.deviceName,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "${peer.availability.label} • ${peer.deviceAddress}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (peer.availability == PeerAvailability.CONNECTED) {
                                    OutlinedButton(onClick = onDisconnectPeer) {
                                        Text("Unpair")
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
            }
        }

        // Direct IP Fallback
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Direct Socket Pair",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Enter the receiver IP shown on its Show QR screen if connecting over hotspot or LAN.",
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
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("manual_connect_button")
                    ) {
                        Text("Pair with IP")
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
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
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
                            text = "Receive via QR",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    if (qrBitmap != null) {
                        Surface(
                            color = Color.White,
                            border = BorderStroke(3.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.size(240.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Aurevia Share Pairing QR Code",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp)
                            )
                        }
                    }

                    if (payload != null) {
                        StatusBadge(
                            label = "${payload.hostIp}:${payload.port}",
                            accentColor = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${payload.deviceName} • Token ${payload.sessionToken.take(10)}…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = onRefresh,
                        shape = CircleShape,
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
                        Text("Rotate Session Token")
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
            runCatching {
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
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
                shape = MaterialTheme.shapes.large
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
                        text = "Camera Access Required",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Allow camera access to scan the receiver's Aurevia pairing code.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { runCatching { cameraPermLauncher.launch(Manifest.permission.CAMERA) } },
                        shape = CircleShape,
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
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var isDisposed by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val laserAnim = rememberInfiniteTransition(label = "laser")
    val laserProgress by laserAnim.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Reverse),
        label = "laserY"
    )
    val laserColor = MaterialTheme.colorScheme.secondary

    DisposableEffect(lifecycleOwner) {
        onDispose {
            isDisposed = true
            runCatching { boundCameraProvider?.unbindAll() }
            runCatching { cameraExecutor.shutdown() }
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
                .clip(MaterialTheme.shapes.large)
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        if (isDisposed || cameraExecutor.isShutdown) return@addListener
                        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) return@addListener
                        runCatching {
                            val cameraProvider = cameraProviderFuture.get()
                            boundCameraProvider = cameraProvider
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { imageAnalysis ->
                                    imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                        try {
                                            if (!pairedSuccess && !isDisposed) {
                                                val decoded = QrCodeHelper.decodeFromImageProxy(imageProxy, reader)
                                                if (!decoded.isNullOrBlank()) {
                                                    previewView.post {
                                                        if (!pairedSuccess && !isDisposed && onQrScanned(decoded)) {
                                                            pairedSuccess = true
                                                        }
                                                    }
                                                }
                                            }
                                        } finally {
                                            imageProxy.close()
                                        }
                                    }
                                }
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                        }.onFailure { ex ->
                            cameraError = ex.message ?: "Camera unavailable on this device"
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            if (cameraError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cameraError ?: "Camera unavailable",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                }
            }

            // Animated laser reticle
            Canvas(modifier = Modifier.fillMaxSize()) {
                val boxSize = size.minDimension * 0.62f
                val left = (size.width - boxSize) / 2f
                val top = (size.height - boxSize) / 2f
                val corner = 24.dp.toPx()
                val stroke = 3.dp.toPx()
                val c = if (pairedSuccess) AureviaSuccess else laserColor

                // Top-left
                drawLine(c, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
                drawLine(c, Offset(left, top), Offset(left, top + corner), stroke, StrokeCap.Round)
                // Top-right
                drawLine(c, Offset(left + boxSize - corner, top), Offset(left + boxSize, top), stroke, StrokeCap.Round)
                drawLine(c, Offset(left + boxSize, top), Offset(left + boxSize, top + corner), stroke, StrokeCap.Round)
                // Bottom-left
                drawLine(c, Offset(left, top + boxSize), Offset(left + corner, top + boxSize), stroke, StrokeCap.Round)
                drawLine(c, Offset(left, top + boxSize - corner), Offset(left, top + boxSize), stroke, StrokeCap.Round)
                // Bottom-right
                drawLine(c, Offset(left + boxSize - corner, top + boxSize), Offset(left + boxSize, top + boxSize), stroke, StrokeCap.Round)
                drawLine(c, Offset(left + boxSize, top + boxSize - corner), Offset(left + boxSize, top + boxSize), stroke, StrokeCap.Round)

                if (!pairedSuccess) {
                    val y = top + boxSize * laserProgress
                    drawLine(
                        color = c.copy(alpha = 0.85f),
                        start = Offset(left + 10.dp.toPx(), y),
                        end = Offset(left + boxSize - 10.dp.toPx(), y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        Text(
            text = if (pairedSuccess) {
                "QR Paired! Switch to Send to start transfer."
            } else {
                "Align the receiver's QR code inside the brackets"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (pairedSuccess) AureviaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
