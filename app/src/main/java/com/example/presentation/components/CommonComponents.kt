package com.example.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.ActiveTransferItem
import com.example.domain.model.ConnectionState
import com.example.domain.model.ConnectionStatusInfo
import com.example.domain.model.IncomingTransferRequest
import com.example.domain.model.TransferDirection
import com.example.domain.model.TransferStatus
import com.example.presentation.Formatters
import com.example.presentation.PairedTarget
import com.example.ui.theme.AureviaError
import com.example.ui.theme.AureviaSuccess
import com.example.ui.theme.AureviaWarning

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun StatusBadge(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.extraSmall
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ConnectionTelemetryCard(
    connectionStatus: ConnectionStatusInfo,
    pairedTarget: PairedTarget?,
    isReceivingServerRunning: Boolean,
    listeningPort: Int,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor by animateColorAsState(
        targetValue = when {
            pairedTarget != null || connectionStatus.state == ConnectionState.CONNECTED -> AureviaSuccess
            isReceivingServerRunning || connectionStatus.state == ConnectionState.DISCOVERING ->
                MaterialTheme.colorScheme.primary
            connectionStatus.state == ConnectionState.ERROR -> AureviaError
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "connectionColor"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Connection Security Status",
                        tint = activeColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when {
                            pairedTarget != null -> "PAIRED TO ${pairedTarget.deviceName}"
                            connectionStatus.state == ConnectionState.CONNECTED -> "WIFI DIRECT LINKED"
                            isReceivingServerRunning -> "RECEIVE ENGINE ACTIVE"
                            else -> "LINK STANDBY"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = activeColor
                    )
                }

                if (pairedTarget != null || connectionStatus.state == ConnectionState.CONNECTED) {
                    TextButton(
                        onClick = onDisconnect,
                        modifier = Modifier.testTag("disconnect_peer_button")
                    ) {
                        Text("Disconnect", color = AureviaError)
                    }
                }
            }

            Text(
                text = when {
                    pairedTarget != null -> "Target ${pairedTarget.hostIp}:${pairedTarget.port} • ${
                        if (pairedTarget.sessionToken.isNotBlank()) "Session token verified" else "Explicit approval required"
                    }"
                    isReceivingServerRunning -> "Listening on ${connectionStatus.localIpAddress ?: "192.168.49.1"}:$listeningPort"
                    else -> connectionStatus.statusDetail
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val p2pState = if (connectionStatus.wifiP2pEnabled) "P2P Ready" else "Wi-Fi P2P Off"
                StatusBadge(
                    label = p2pState,
                    accentColor = if (connectionStatus.wifiP2pEnabled) AureviaSuccess else AureviaWarning
                )
                connectionStatus.localIpAddress?.let { ip ->
                    StatusBadge(
                        label = "IP $ip",
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun ActiveTransferCard(
    item: ActiveTransferItem,
    onPause: (String) -> Unit,
    onRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (item.status) {
        TransferStatus.COMPLETED -> AureviaSuccess
        TransferStatus.FAILED -> AureviaError
        TransferStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        TransferStatus.PAUSED -> AureviaWarning
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("transfer_item_card_${item.transferId}"),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (item.direction == TransferDirection.SEND) {
                            Icons.AutoMirrored.Filled.CallMade
                        } else {
                            Icons.AutoMirrored.Filled.CallReceived
                        },
                        contentDescription = if (item.direction == TransferDirection.SEND) "Sending" else "Receiving",
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${if (item.direction == TransferDirection.SEND) "To" else "From"} ${item.peerName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusBadge(label = item.status.name.replace('_', ' '), accentColor = statusColor)
            }

            LinearProgressIndicator(
                progress = { item.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(MaterialTheme.shapes.extraSmall),
                color = statusColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${Formatters.formatBytes(item.bytesTransferred)} / ${Formatters.formatBytes(item.totalBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (item.status == TransferStatus.IN_PROGRESS) {
                        Text(
                            text = Formatters.formatSpeed(item.speedMbPerSec),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "ETA ${Formatters.formatEta(item.etaSeconds)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (item.status == TransferStatus.COMPLETED && item.verifiedSha256.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = "SHA-256 Verified",
                                tint = AureviaSuccess,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "SHA-256 ${item.verifiedSha256.take(8)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AureviaSuccess
                            )
                        }
                    }
                }
            }

            if (!item.errorMessage.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Transfer error",
                        tint = AureviaError,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = item.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = AureviaError
                    )
                }
            }

            val isActive = item.status == TransferStatus.IN_PROGRESS ||
                item.status == TransferStatus.QUEUED ||
                item.status == TransferStatus.AWAITING_APPROVAL
            val canResume = (item.status == TransferStatus.FAILED || item.status == TransferStatus.PAUSED) &&
                item.direction == TransferDirection.SEND

            if (isActive || canResume) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.status == TransferStatus.IN_PROGRESS && item.direction == TransferDirection.SEND) {
                        IconButton(
                            onClick = { onPause(item.transferId) },
                            modifier = Modifier.testTag("pause_transfer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Pause,
                                contentDescription = "Pause transfer",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (canResume) {
                        TextButton(
                            onClick = { onRetry(item.transferId) },
                            modifier = Modifier.testTag("retry_transfer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Resume transfer",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (item.bytesTransferred > 0L) "Resume" else "Retry")
                        }
                    }
                    if (isActive || canResume) {
                        IconButton(
                            onClick = { onCancel(item.transferId) },
                            modifier = Modifier.testTag("cancel_transfer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel transfer",
                                tint = AureviaError,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IncomingTransferApprovalDialog(
    request: IncomingTransferRequest,
    onAccept: (trustSender: Boolean) -> Unit,
    onDecline: () -> Unit
) {
    var trustDevice by remember(request.sessionId) { mutableStateOf(request.isTrustedPeer) }

    AlertDialog(
        onDismissRequest = onDecline,
        icon = {
            Icon(
                imageVector = if (request.tokenVerified) Icons.Default.CheckCircle else Icons.Default.Lock,
                contentDescription = "Transfer security check",
                tint = if (request.tokenVerified) AureviaSuccess else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Incoming Transfer Request",
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${request.senderName} (${request.remoteAddress}) wants to send ${request.files.size} file(s) totaling ${Formatters.formatBytes(request.totalBytes)}.",
                    style = MaterialTheme.typography.bodyLarge
                )
                StatusBadge(
                    label = if (request.tokenVerified) "QR Session Token Verified" else "Unpaired Peer — Manual Verification",
                    accentColor = if (request.tokenVerified) AureviaSuccess else AureviaWarning
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    request.files.take(4).forEach { file ->
                        Text(
                            text = "• ${file.fileName} (${Formatters.formatBytes(file.sizeBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (request.files.size > 4) {
                        Text(
                            text = "+ ${request.files.size - 4} more file(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (request.senderDeviceId.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = trustDevice,
                            onCheckedChange = { trustDevice = it }
                        )
                        Text(
                            text = "Trust ${request.senderName} for future transfers",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAccept(trustDevice) },
                modifier = Modifier.testTag("accept_incoming_button")
            ) {
                Text("Accept")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDecline,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AureviaError),
                modifier = Modifier.testTag("decline_incoming_button")
            ) {
                Text("Decline")
            }
        }
    )
}
