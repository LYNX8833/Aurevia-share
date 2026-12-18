package com.example.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.database.TransferHistoryEntity
import com.example.domain.model.ActiveTransferItem
import com.example.domain.model.AppSettings
import com.example.domain.model.ConnectionStatusInfo
import com.example.domain.model.PeerAvailability
import com.example.domain.model.PeerDevice
import com.example.domain.model.TransferDirection
import com.example.domain.model.TransferStatus
import com.example.presentation.Formatters
import com.example.presentation.PairedTarget
import com.example.presentation.components.ActiveTransferCard
import com.example.presentation.components.AureviaBrandMark
import com.example.presentation.components.ConnectionTelemetryStrip
import com.example.presentation.components.FileTypeAvatar
import com.example.presentation.components.SectionHeader
import com.example.presentation.components.StatusBadge
import com.example.presentation.components.TransferStreamVisualizerCard
import com.example.ui.theme.AureviaError
import com.example.ui.theme.AureviaSuccess
import com.example.ui.theme.AureviaWarning

@Composable
fun HomeScreen(
    settings: AppSettings,
    connectionStatus: ConnectionStatusInfo,
    pairedTarget: PairedTarget?,
    peers: List<PeerDevice>,
    activeTransfers: List<ActiveTransferItem>,
    recentHistory: List<TransferHistoryEntity>,
    selectedQueueCount: Int,
    isReceivingServerRunning: Boolean,
    listeningPort: Int,
    onSendFilesClick: () -> Unit,
    onReceiveFilesClick: () -> Unit,
    onStopReceiveClick: () -> Unit,
    onOpenQrPairing: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenSettings: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onDisconnectPeer: () -> Unit,
    onPauseTransfer: (String) -> Unit,
    onRetryTransfer: (String) -> Unit,
    onCancelTransfer: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onClearFinishedTransfers: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val glowColor = MaterialTheme.colorScheme.primary
    val accentGlow = MaterialTheme.colorScheme.secondary

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.03f),
                        radius = size.width * 0.85f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentGlow.copy(alpha = 0.09f), Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.20f),
                        radius = size.width * 0.55f
                    )
                )
            },
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AureviaBrandMark()
                    Column {
                        Text(
                            text = "Aurevia Share",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = settings.deviceName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenQrPairing,
                        modifier = Modifier.testTag("home_qr_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "Scan QR Code",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Primary Transfer Action Deck
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Hero Send Surface
                Surface(
                    onClick = onSendFilesClick,
                    shape = MaterialTheme.shapes.large,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .testTag("home_send_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary,
                                        Color(0xFF0A47B8)
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.TopStart),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = CircleShape
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (selectedQueueCount > 0) "$selectedQueueCount QUEUED" else "HIGH-SPEED P2P",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            Text(
                                text = "Send Files",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White
                            )
                            Text(
                                text = "Photos, videos, APKs, documents & folders",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open file picker",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Secondary Row: Receive + Scan QR
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        onClick = {
                            if (isReceivingServerRunning) onStopReceiveClick() else onReceiveFilesClick()
                        },
                        color = if (isReceivingServerRunning) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = if (isReceivingServerRunning) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(86.dp)
                            .testTag("home_receive_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Receive",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (isReceivingServerRunning) "Listening" else "Receive",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isReceivingServerRunning) "Tap to stop" else "Show QR",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = onOpenQrPairing,
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(86.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = "Scan QR",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Scan QR",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Instant pair",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Link Telemetry Strip
        item {
            ConnectionTelemetryStrip(
                connectionStatus = connectionStatus,
                pairedTarget = pairedTarget,
                isReceivingServerRunning = isReceivingServerRunning,
                listeningPort = listeningPort,
                onDisconnect = onDisconnectPeer
            )
        }

        // Active Transfers
        if (activeTransfers.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Active Transfers",
                    subtitle = "${activeTransfers.size} transfer(s) in queue"
                )
            }
            item {
                TransferStreamVisualizerCard(
                    transfers = activeTransfers,
                    onClearFinished = onClearFinishedTransfers
                )
            }
            items(activeTransfers, key = { it.transferId }) { transfer ->
                ActiveTransferCard(
                    item = transfer,
                    onPause = onPauseTransfer,
                    onRetry = onRetryTransfer,
                    onCancel = onCancelTransfer
                )
            }
        }

        // Nearby Devices Section
        item {
            SectionHeader(
                title = "Nearby Devices",
                subtitle = if (peers.isEmpty()) "Wi-Fi Direct radar" else "${peers.size} device(s) found",
                actionLabel = "Open Radar",
                onAction = onOpenDiscover
            )
        }

        if (peers.isEmpty()) {
            item {
                Surface(
                    onClick = onOpenDiscover,
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiTethering,
                                contentDescription = "Open Radar",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Scan for nearby Android devices",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Tap to launch Wi-Fi Direct discovery or pair via QR",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        peers.take(3).forEachIndexed { idx, peer ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                            PeerCompactRow(peer = peer, onConnect = { onConnectPeer(peer.deviceAddress) })
                        }
                    }
                }
            }
        }

        // Recent Transfers Section (Sleek borderless list)
        item {
            SectionHeader(
                title = "Recent Activity",
                actionLabel = if (recentHistory.isNotEmpty()) "See All" else null,
                onAction = if (recentHistory.isNotEmpty()) onOpenHistory else null
            )
        }

        if (recentHistory.isEmpty()) {
            item {
                Text(
                    text = "Completed and verified transfers will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        } else {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        recentHistory.forEachIndexed { idx, record ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                            RecentActivityRow(record = record, onClick = onOpenHistory)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeerCompactRow(
    peer: PeerDevice,
    onConnect: () -> Unit
) {
    val badgeColor = when (peer.availability) {
        PeerAvailability.CONNECTED -> AureviaSuccess
        PeerAvailability.AVAILABLE -> MaterialTheme.colorScheme.primary
        PeerAvailability.INVITED -> AureviaWarning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = peer.availability == PeerAvailability.AVAILABLE, onClick = onConnect)
            .padding(horizontal = 16.dp, vertical = 14.dp),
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
                tint = badgeColor,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.deviceName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = peer.availability.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (peer.availability == PeerAvailability.AVAILABLE) {
            TextButton(onClick = onConnect) {
                Text("Connect")
            }
        } else {
            StatusBadge(label = peer.availability.label, accentColor = badgeColor)
        }
    }
}

@Composable
private fun RecentActivityRow(
    record: TransferHistoryEntity,
    onClick: () -> Unit
) {
    val status = record.statusEnum()
    val statusColor = when (status) {
        TransferStatus.COMPLETED -> AureviaSuccess
        TransferStatus.FAILED -> AureviaError
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FileTypeAvatar(fileName = record.fileName, mimeType = record.mimeType)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.fileName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val verb = if (record.directionEnum() == TransferDirection.SEND) "Sent to" else "From"
            Text(
                text = "$verb ${record.peerName} • ${Formatters.formatBytes(record.totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (status == TransferStatus.COMPLETED) {
            Icon(
                imageVector = Icons.Default.VerifiedUser,
                contentDescription = "SHA-256 Verified",
                tint = AureviaSuccess,
                modifier = Modifier.size(18.dp)
            )
        } else {
            StatusBadge(label = status.name, accentColor = statusColor)
        }
    }
}
