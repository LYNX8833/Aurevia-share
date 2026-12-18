package com.example.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.ActiveTransferItem
import com.example.domain.model.ConnectionState
import com.example.domain.model.ConnectionStatusInfo
import com.example.domain.model.FileCategory
import com.example.domain.model.IncomingTransferRequest
import com.example.domain.model.PeerDevice
import com.example.domain.model.TransferDirection
import com.example.domain.model.TransferStatus
import com.example.presentation.Formatters
import com.example.presentation.PairedTarget
import com.example.storage.AndroidStorageRepository
import com.example.ui.theme.AureviaElectricBlue
import com.example.ui.theme.AureviaElectricBlueBright
import com.example.ui.theme.AureviaError
import com.example.ui.theme.AureviaSuccess
import com.example.ui.theme.AureviaViolet
import com.example.ui.theme.AureviaWarning
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AureviaBrandMark(
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.secondary
    Canvas(modifier = modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val leftBeam = Path().apply {
            moveTo(w * 0.14f, h * 0.85f)
            lineTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.68f, h * 0.48f)
        }
        val rightBeam = Path().apply {
            moveTo(w * 0.34f, h * 0.85f)
            lineTo(w * 0.72f, h * 0.46f)
            lineTo(w * 0.86f, h * 0.85f)
        }
        drawPath(
            path = leftBeam,
            color = primary,
            style = Stroke(width = w * 0.13f, cap = StrokeCap.Round)
        )
        drawPath(
            path = rightBeam,
            color = accent,
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun RadarPulseVisualizer(
    isScanning: Boolean,
    peers: List<PeerDevice>,
    onPeerClick: (PeerDevice) -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "sweep"
    )
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "ring"
    )

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val ringBorder = MaterialTheme.colorScheme.outline

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = if (isScanning) 0.18f else 0.08f),
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension * 0.44f

            listOf(0.35f, 0.68f, 1.0f).forEach { factor ->
                drawCircle(
                    color = ringBorder.copy(alpha = 0.7f),
                    radius = maxRadius * factor,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }

            if (isScanning) {
                drawCircle(
                    color = secondary.copy(alpha = (1f - ringScale) * 0.45f),
                    radius = maxRadius * ringScale,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )

                val rad = Math.toRadians(sweepAngle.toDouble())
                val end = Offset(
                    center.x + (maxRadius * cos(rad)).toFloat(),
                    center.y + (maxRadius * sin(rad)).toFloat()
                )
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(primary.copy(alpha = 0.1f), secondary),
                        start = center,
                        end = end
                    ),
                    start = center,
                    end = end,
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Center self node
            drawCircle(
                color = primary,
                radius = 7.dp.toPx(),
                center = center
            )
            drawCircle(
                color = Color.White,
                radius = 2.5.dp.toPx(),
                center = center
            )
        }

        // Plotted interactive peer chips around radar
        peers.take(4).forEachIndexed { idx, peer ->
            val align = when (idx) {
                0 -> Alignment.TopStart
                1 -> Alignment.TopEnd
                2 -> Alignment.BottomStart
                else -> Alignment.BottomEnd
            }
            Surface(
                onClick = { onPeerClick(peer) },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                shape = CircleShape,
                modifier = Modifier
                    .align(align)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(AureviaSuccess)
                    )
                    Text(
                        text = peer.deviceName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            text = if (isScanning) "SCANNING 5 GHz P2P SPECTRUM…" else if (peers.isEmpty()) "READY TO DISCOVER NEARBY" else "${peers.size} PEER(S) IN RANGE",
            style = MaterialTheme.typography.labelSmall,
            color = if (isScanning) secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
        )
    }
}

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
        shape = CircleShape
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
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
fun ConnectionTelemetryStrip(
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
                MaterialTheme.colorScheme.secondary
            connectionStatus.state == ConnectionState.ERROR -> AureviaError
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "connectionColor"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(activeColor)
                )
                Column {
                    Text(
                        text = when {
                            pairedTarget != null -> "Paired • ${pairedTarget.deviceName}"
                            connectionStatus.state == ConnectionState.CONNECTED -> "Wi-Fi Direct Connected"
                            isReceivingServerRunning -> "Receive Host Active"
                            else -> "Offline Link Standby"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            pairedTarget != null -> "${pairedTarget.hostIp}:${pairedTarget.port} • ${
                                if (pairedTarget.sessionToken.isNotBlank()) "Token verified" else "Approval required"
                            }"
                            isReceivingServerRunning -> "Listening ${connectionStatus.localIpAddress ?: "192.168.49.1"}:$listeningPort"
                            else -> connectionStatus.statusDetail
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (pairedTarget != null || connectionStatus.state == ConnectionState.CONNECTED) {
                TextButton(
                    onClick = onDisconnect,
                    modifier = Modifier.testTag("disconnect_peer_button")
                ) {
                    Text("Unpair", color = AureviaError)
                }
            } else {
                StatusBadge(
                    label = if (connectionStatus.wifiP2pEnabled) "P2P ON" else "WI-FI OFF",
                    accentColor = if (connectionStatus.wifiP2pEnabled) AureviaSuccess else AureviaWarning
                )
            }
        }
    }
}

@Composable
fun FileTypeAvatar(
    fileName: String,
    mimeType: String,
    modifier: Modifier = Modifier
) {
    val category = AndroidStorageRepository.classifyFile(fileName, mimeType)
    val (icon, tint) = fileCategoryVisual(category)
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(MaterialTheme.shapes.small)
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = category.label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

fun fileCategoryVisual(category: FileCategory): Pair<ImageVector, Color> {
    return when (category) {
        FileCategory.IMAGE -> Icons.Default.Image to AureviaElectricBlue
        FileCategory.VIDEO -> Icons.Default.VideoFile to AureviaViolet
        FileCategory.AUDIO -> Icons.Default.AudioFile to AureviaSuccess
        FileCategory.APK -> Icons.Default.Android to AureviaWarning
        FileCategory.DOCUMENT -> Icons.Default.Description to AureviaElectricBlueBright
        FileCategory.OTHER -> Icons.Default.InsertDriveFile to AureviaElectricBlue
    }
}

@Composable
fun TransferStreamVisualizerCard(
    transfers: List<ActiveTransferItem>,
    onClearFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (transfers.isEmpty()) return

    val activeItems = transfers.filter {
        it.status == TransferStatus.IN_PROGRESS ||
            it.status == TransferStatus.QUEUED ||
            it.status == TransferStatus.AWAITING_APPROVAL ||
            it.status == TransferStatus.VERIFYING
    }
    val completedCount = transfers.count { it.status == TransferStatus.COMPLETED }
    val allFinished = activeItems.isEmpty()
    val hasFailures = transfers.any { it.status == TransferStatus.FAILED }

    val totalBytes = transfers.sumOf { it.totalBytes }.coerceAtLeast(1L)
    val movedBytes = transfers.sumOf {
        if (it.status == TransferStatus.COMPLETED) it.totalBytes else it.bytesTransferred
    }.coerceIn(0L, totalBytes)
    val rawProgress = movedBytes.toFloat() / totalBytes.toFloat()
    val animatedBatchProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "batchProgress"
    )
    val totalSpeedMb = activeItems
        .filter { it.status == TransferStatus.IN_PROGRESS }
        .sumOf { it.speedMbPerSec }
    val batchEtaSeconds = Formatters.computeBatchEtaSeconds(transfers)

    val accentColor by animateColorAsState(
        targetValue = when {
            allFinished && !hasFailures && completedCount > 0 -> AureviaSuccess
            allFinished && hasFailures -> AureviaWarning
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(350),
        label = "streamAccent"
    )
    val secondaryColor = MaterialTheme.colorScheme.secondary

    val infiniteTransition = rememberInfiniteTransition(label = "streamWave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("transfer_stream_visualizer"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val baseLineY = h * 0.64f

                    // Subtle background tint gradient
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.16f),
                                Color.Transparent
                            )
                        )
                    )

                    if (!allFinished) {
                        val amplitude = (h * 0.16f) * (0.45f + 0.55f * (totalSpeedMb.coerceIn(0.0, 20.0) / 20.0).toFloat())
                        val backWave = Path().apply {
                            moveTo(0f, baseLineY)
                            var x = 0f
                            val step = 12f
                            while (x <= w + step) {
                                val nx = x / w
                                val y = baseLineY + sin(nx * 4.5f * PI.toFloat() - wavePhase * 1.4f) * (amplitude * 0.7f)
                                lineTo(x, y)
                                x += step
                            }
                        }
                        drawPath(
                            path = backWave,
                            color = secondaryColor.copy(alpha = 0.28f),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )

                        val frontWave = Path().apply {
                            moveTo(0f, baseLineY)
                            var x = 0f
                            val step = 10f
                            while (x <= w + step) {
                                val nx = x / w
                                val y = baseLineY + sin(nx * 3.5f * PI.toFloat() + wavePhase) * amplitude
                                lineTo(x, y)
                                x += step
                            }
                        }
                        drawPath(
                            path = frontWave,
                            brush = Brush.horizontalGradient(listOf(accentColor, secondaryColor)),
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    } else {
                        drawLine(
                            color = accentColor.copy(alpha = 0.4f),
                            start = Offset(0f, baseLineY),
                            end = Offset(w, baseLineY),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when {
                                allFinished && !hasFailures && completedCount > 0 -> "Transfer Complete"
                                allFinished && hasFailures -> "Batch Finished with Errors"
                                activeItems.any { it.status == TransferStatus.VERIFYING } -> "Verifying SHA-256..."
                                else -> "Streaming Data"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (allFinished) {
                                "$completedCount/${transfers.size} verified • ${Formatters.formatBytes(movedBytes)}"
                            } else {
                                "${activeItems.size} active • ${Formatters.formatBytes(movedBytes)} / ${Formatters.formatBytes(totalBytes)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (allFinished) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${(animatedBatchProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.headlineMedium,
                            color = accentColor
                        )
                        if (allFinished) {
                            TextButton(onClick = onClearFinished) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            AnimatedTransferProgressBar(
                progress = animatedBatchProgress,
                isActive = !allFinished,
                accentColor = accentColor,
                secondaryColor = secondaryColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = if (allFinished) 14.dp else 10.dp)
                    .height(7.dp)
            )

            if (!allFinished) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = secondaryColor.copy(alpha = 0.14f),
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = "Live transfer speed",
                                tint = secondaryColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = Formatters.formatSpeed(totalSpeedMb),
                                style = MaterialTheme.typography.labelLarge,
                                color = secondaryColor,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("batch_transfer_speed")
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "Estimated time remaining",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (batchEtaSeconds >= 0L) {
                                    "ETA ${Formatters.formatEta(batchEtaSeconds)}"
                                } else {
                                    "Estimating…"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("batch_transfer_eta")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TransferOrbitRing(
    progress: Float,
    status: TransferStatus,
    direction: TransferDirection,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = if (status == TransferStatus.COMPLETED) 1f else progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "ringProgress"
    )
    val animatedColor by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 280),
        label = "ringColor"
    )

    val isActive = status == TransferStatus.IN_PROGRESS ||
        status == TransferStatus.QUEUED ||
        status == TransferStatus.AWAITING_APPROVAL ||
        status == TransferStatus.VERIFYING

    val infiniteTransition = rememberInfiniteTransition(label = "orbit")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "spin"
    )

    val checkAnim = remember { Animatable(if (status == TransferStatus.COMPLETED) 1f else 0f) }
    val pulseAnim = remember { Animatable(0f) }
    LaunchedEffect(status) {
        if (status == TransferStatus.COMPLETED) {
            checkAnim.snapTo(0f)
            pulseAnim.snapTo(0f)
            checkAnim.animateTo(1f, animationSpec = tween(360, easing = FastOutSlowInEasing))
            pulseAnim.animateTo(1f, animationSpec = tween(480, easing = FastOutSlowInEasing))
        } else {
            checkAnim.snapTo(0f)
            pulseAnim.snapTo(0f)
        }
    }

    val trackColor = MaterialTheme.colorScheme.background
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier.size(42.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 3.dp.toPx()
            val inset = strokeW / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Celebratory ripple ring on completion
            if (status == TransferStatus.COMPLETED && pulseAnim.value in 0.01f..0.99f) {
                val expand = pulseAnim.value
                drawCircle(
                    color = animatedColor.copy(alpha = (1f - expand) * 0.45f),
                    radius = (size.minDimension / 2f) * (0.72f + 0.35f * expand),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Track ring
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )

            // Active progress arc
            val sweep = if (status == TransferStatus.COMPLETED) 360f else (animatedProgress * 360f).coerceAtLeast(if (isActive) 18f else 0f)
            if (sweep > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(animatedColor, secondaryColor, animatedColor)),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }

            // Orbital spinning indicator during active streaming/verifying
            if (isActive) {
                drawArc(
                    color = secondaryColor.copy(alpha = 0.65f),
                    startAngle = spinAngle - 90f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Animated stroke-drawn checkmark on completion
            if (status == TransferStatus.COMPLETED) {
                val w = size.width
                val h = size.height
                val fullCheck = Path().apply {
                    moveTo(w * 0.30f, h * 0.52f)
                    lineTo(w * 0.45f, h * 0.66f)
                    lineTo(w * 0.72f, h * 0.36f)
                }
                val drawnCheck = Path()
                val measure = PathMeasure().apply { setPath(fullCheck, false) }
                measure.getSegment(0f, measure.length * checkAnim.value, drawnCheck, true)
                drawPath(
                    path = drawnCheck,
                    color = animatedColor,
                    style = Stroke(
                        width = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        if (status != TransferStatus.COMPLETED) {
            Icon(
                imageVector = if (direction == TransferDirection.SEND) {
                    Icons.AutoMirrored.Filled.CallMade
                } else {
                    Icons.AutoMirrored.Filled.CallReceived
                },
                contentDescription = if (direction == TransferDirection.SEND) "Sending" else "Receiving",
                tint = animatedColor,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun AnimatedTransferProgressBar(
    progress: Float,
    isActive: Boolean,
    accentColor: Color,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "barProgress"
    )
    val animatedColor by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 260),
        label = "barColor"
    )
    val trackColor = MaterialTheme.colorScheme.background

    val infiniteTransition = rememberInfiniteTransition(label = "barShimmer")
    val shimmerFraction by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(tween(1250, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer"
    )

    Canvas(modifier = modifier) {
        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = trackColor,
            cornerRadius = corner
        )

        val fillWidth = (size.width * animatedProgress).coerceIn(0f, size.width)
        if (fillWidth > 0f) {
            val fillSize = Size(fillWidth, size.height)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(animatedColor, secondaryColor),
                    startX = 0f,
                    endX = fillWidth.coerceAtLeast(1f)
                ),
                size = fillSize,
                cornerRadius = corner
            )

            if (isActive && fillWidth > size.height) {
                clipRect(right = fillWidth) {
                    val shimmerWidth = size.width * 0.28f
                    val shimmerCenter = shimmerFraction * size.width
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.42f),
                                Color.Transparent
                            ),
                            startX = shimmerCenter - shimmerWidth / 2f,
                            endX = shimmerCenter + shimmerWidth / 2f
                        ),
                        size = fillSize,
                        cornerRadius = corner
                    )
                }

                // Subtle leading glow bead
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = size.height * 0.42f,
                    center = Offset((fillWidth - size.height * 0.5f).coerceAtLeast(size.height * 0.5f), size.height / 2f)
                )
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
    val statusColor by animateColorAsState(
        targetValue = when (item.status) {
            TransferStatus.COMPLETED -> AureviaSuccess
            TransferStatus.FAILED -> AureviaError
            TransferStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
            TransferStatus.PAUSED -> AureviaWarning
            TransferStatus.VERIFYING -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(280),
        label = "transferStatusColor"
    )
    val isStreaming = item.status == TransferStatus.IN_PROGRESS ||
        item.status == TransferStatus.QUEUED ||
        item.status == TransferStatus.AWAITING_APPROVAL ||
        item.status == TransferStatus.VERIFYING

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("transfer_item_card_${item.transferId}"),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TransferOrbitRing(
                        progress = item.progressFraction,
                        status = item.status,
                        direction = item.direction,
                        accentColor = statusColor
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
                Text(
                    text = if (item.status == TransferStatus.COMPLETED) "100%" else "${(item.progressFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    color = statusColor
                )
            }

            AnimatedTransferProgressBar(
                progress = if (item.status == TransferStatus.COMPLETED) 1f else item.progressFraction,
                isActive = isStreaming,
                accentColor = statusColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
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
                if (item.status == TransferStatus.COMPLETED && item.verifiedSha256.isNotBlank()) {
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
                } else {
                    StatusBadge(
                        label = if (item.status == TransferStatus.IN_PROGRESS) {
                            if (item.direction == TransferDirection.SEND) "SENDING" else "RECEIVING"
                        } else {
                            item.status.name.replace('_', ' ')
                        },
                        accentColor = statusColor
                    )
                }
            }

            if (item.status == TransferStatus.IN_PROGRESS) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = "Transfer speed",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = Formatters.formatSpeed(item.speedMbPerSec),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("transfer_speed_${item.transferId}")
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "Estimated time remaining",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (item.etaSeconds >= 0L) {
                                    "ETA ${Formatters.formatEta(item.etaSeconds)}"
                                } else {
                                    "Estimating…"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("transfer_eta_${item.transferId}")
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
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
                text = "Incoming Transfer",
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${request.senderName} (${request.remoteAddress}) wants to send ${request.files.size} file(s) • ${Formatters.formatBytes(request.totalBytes)}",
                    style = MaterialTheme.typography.bodyLarge
                )
                StatusBadge(
                    label = if (request.tokenVerified) "QR Token Verified" else "Manual Peer Verification",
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { trustDevice = !trustDevice }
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
