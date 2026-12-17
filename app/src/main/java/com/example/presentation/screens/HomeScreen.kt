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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.presentation.components.ConnectionTelemetryCard
import com.example.presentation.components.SectionHeader
import com.example.presentation.components.StatusBadge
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
    isReceivingServerRunning: Boolean,
    listeningPort: Int,
    onSendFilesClick: () -> Unit,
    onReceiveFilesClick: () -> Unit,
    onStopReceiveClick: () -> Unit,
    onOpenQrPairing: () -> Unit,
    onOpenDiscover: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onDisconnectPeer: () -> Unit,
    onPauseTransfer: (String) -> Unit,
    onRetryTransfer: (String) -> Unit,
    onCancelTransfer: (String) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glowColor = MaterialTheme.colorScheme.primary

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.04f),
                        radius = size.width * 0.75f
                    )
                )
            },
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "AUREVIA SHARE",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${settings.deviceName}  •  Aurevia Labs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = onOpenQrPairing,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.testTag("home_qr_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = "QR Pairing",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "QR Pair",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Primary Send & Receive Command Deck
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onSendFilesClick,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1.15f)
                        .height(116.dp)
                        .testTag("home_send_button")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                                    shape = MaterialTheme.shapes.small
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = "Send Files",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Send Files",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Media, APKs & folders",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                Surface(
                    onClick = {
                        if (isReceivingServerRunning) onStopReceiveClick() else onReceiveFilesClick()
                    },
                    color = if (isReceivingServerRunning) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isReceivingServerRunning) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(116.dp)
                        .testTag("home_receive_button")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    shape = MaterialTheme.shapes.small
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Receive Files",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isReceivingServerRunning) "Receiving" else "Receive",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isReceivingServerRunning) "Tap to stop" else "Host P2P + QR",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Connection Status Banner
        item {
            ConnectionTelemetryCard(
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
                    subtitle = "${activeTransfers.size} job(s) in pipeline"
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

        // Nearby Devices Preview
        item {
            SectionHeader(
                title = "Nearby Devices",
                subtitle = if (peers.isEmpty()) "Wi-Fi Direct peer discovery" else "${peers.size} device(s) detected",
                actionLabel = "Scan & Pair",
                onAction = onOpenDiscover
            )
        }

        if (peers.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WifiTethering,
                            contentDescription = "No nearby devices",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "No nearby Wi-Fi Direct peers yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tap Scan & Pair to discover devices or pair instantly via QR code.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(peers.take(3), key = { it.deviceAddress }) { peer ->
                PeerPreviewRow(peer = peer, onConnect = { onConnectPeer(peer.deviceAddress) })
            }
        }

        // Recent Transfers Preview (from Room)
        item {
            SectionHeader(
                title = "Recent Transfers",
                subtitle = "Verified transfer log",
                actionLabel = if (recentHistory.isNotEmpty()) "View All" else null,
                onAction = if (recentHistory.isNotEmpty()) onOpenHistory else null
            )
        }

        if (recentHistory.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "No transfer history yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Completed, failed, and cancelled transfers with SHA-256 verification appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(recentHistory, key = { it.id }) { record ->
                RecentHistoryRow(record = record, onClick = onOpenHistory)
            }
        }
    }
}

@Composable
private fun PeerPreviewRow(
    peer: PeerDevice,
    onConnect: () -> Unit
) {
    val badgeColor = when (peer.availability) {
        PeerAvailability.CONNECTED -> AureviaSuccess
        PeerAvailability.AVAILABLE -> MaterialTheme.colorScheme.primary
        PeerAvailability.INVITED -> AureviaWarning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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
                    contentDescription = "Peer device",
                    tint = badgeColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peer.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${peer.availability.label} • ${peer.deviceAddress}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (peer.availability == PeerAvailability.AVAILABLE) {
                OutlinedButton(onClick = onConnect) {
                    Text("Connect")
                }
            } else {
                StatusBadge(label = peer.availability.label, accentColor = badgeColor)
            }
        }
    }
}

@Composable
private fun RecentHistoryRow(
    record: TransferHistoryEntity,
    onClick: () -> Unit
) {
    val status = record.statusEnum()
    val statusColor = when (status) {
        TransferStatus.COMPLETED -> AureviaSuccess
        TransferStatus.FAILED -> AureviaError
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (record.directionEnum() == TransferDirection.SEND) {
                        Icons.AutoMirrored.Filled.CallMade
                    } else {
                        Icons.AutoMirrored.Filled.CallReceived
                    },
                    contentDescription = record.direction,
                    tint = statusColor,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${Formatters.formatBytes(record.totalBytes)} • ${record.peerName} • ${Formatters.formatTimestamp(record.timestampMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (status == TransferStatus.COMPLETED) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = "Verified",
                    tint = AureviaSuccess,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                StatusBadge(label = status.name, accentColor = statusColor)
            }
        }
    }
}
