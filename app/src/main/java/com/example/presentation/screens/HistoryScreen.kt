package com.example.presentation.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.database.TransferHistoryEntity
import com.example.domain.model.TransferDirection
import com.example.domain.model.TransferStatus
import com.example.presentation.Formatters
import com.example.presentation.components.FileTypeAvatar
import com.example.presentation.components.SectionHeader
import com.example.presentation.components.StatusBadge
import com.example.ui.theme.AureviaError
import com.example.ui.theme.AureviaSuccess
import com.example.ui.theme.AureviaWarning

@Composable
fun HistoryScreen(
    history: List<TransferHistoryEntity>,
    onDeleteRecord: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var statusFilter by remember { mutableStateOf<TransferStatus?>(null) }

    val filtered = remember(history, statusFilter) {
        if (statusFilter == null) history else history.filter { it.statusEnum() == statusFilter }
    }
    val completedRecords = remember(history) { history.filter { it.statusEnum() == TransferStatus.COMPLETED } }
    val totalCompletedBytes = remember(completedRecords) { completedRecords.sumOf { it.totalBytes } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Activity",
                subtitle = "${history.size} recorded transfers",
                actionLabel = if (history.isNotEmpty()) "Clear All" else null,
                onAction = if (history.isNotEmpty()) onClearHistory else null
            )
        }

        // Summary Metrics Strip
        if (history.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricChipCard(
                        label = "VERIFIED",
                        value = "${completedRecords.size}",
                        modifier = Modifier.weight(1f)
                    )
                    MetricChipCard(
                        label = "DATA MOVED",
                        value = Formatters.formatBytes(totalCompletedBytes),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("All (${history.size})") },
                    modifier = Modifier.testTag("history_filter_all")
                )
                listOf(TransferStatus.COMPLETED, TransferStatus.FAILED, TransferStatus.CANCELLED).forEach { status ->
                    val count = history.count { it.statusEnum() == status }
                    FilterChip(
                        selected = statusFilter == status,
                        onClick = { statusFilter = if (statusFilter == status) null else status },
                        label = {
                            Text("${status.name.lowercase().replaceFirstChar { it.uppercase() }} ($count)")
                        },
                        modifier = Modifier.testTag("history_filter_${status.name.lowercase()}")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Empty transfer history",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "No matching transfers",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Completed, failed, and cancelled transfers are saved locally with SHA-256 verification.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                        filtered.forEachIndexed { idx, entity ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                            HistoryDetailRow(
                                entity = entity,
                                onDelete = { onDeleteRecord(entity.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricChipCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun HistoryDetailRow(
    entity: TransferHistoryEntity,
    onDelete: () -> Unit
) {
    val status = entity.statusEnum()
    val statusColor = when (status) {
        TransferStatus.COMPLETED -> AureviaSuccess
        TransferStatus.FAILED -> AureviaError
        TransferStatus.CANCELLED -> AureviaWarning
        else -> MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("history_card_${entity.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                FileTypeAvatar(fileName = entity.fileName, mimeType = entity.mimeType)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val dirLabel = if (entity.directionEnum() == TransferDirection.SEND) "Sent to" else "From"
                    Text(
                        text = "$dirLabel ${entity.peerName} • ${Formatters.formatTimestamp(entity.timestampMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_history_button_${entity.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete history entry",
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Formatters.formatBytes(entity.bytesTransferred),
                style = MaterialTheme.typography.labelMedium
            )
            if (entity.averageSpeedMbPerSec > 0.0) {
                Text(
                    text = Formatters.formatSpeed(entity.averageSpeedMbPerSec),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            if (status == TransferStatus.COMPLETED && entity.sha256.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "Verified",
                        tint = AureviaSuccess,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = entity.sha256.take(8),
                        style = MaterialTheme.typography.labelSmall,
                        color = AureviaSuccess
                    )
                }
            } else {
                StatusBadge(label = status.name, accentColor = statusColor)
            }
        }

        if (!entity.errorMessage.isNullOrBlank()) {
            Text(
                text = entity.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = AureviaError
            )
        }
    }
}
