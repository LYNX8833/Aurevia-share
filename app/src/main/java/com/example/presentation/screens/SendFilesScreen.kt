package com.example.presentation.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.ActiveTransferItem
import com.example.domain.model.ConnectionStatusInfo
import com.example.domain.model.FileCategory
import com.example.domain.model.FileSelectionItem
import com.example.presentation.Formatters
import com.example.presentation.PairedTarget
import com.example.presentation.components.ActiveTransferCard
import com.example.presentation.components.FileTypeAvatar
import com.example.presentation.components.SectionHeader
import com.example.presentation.components.TransferStreamVisualizerCard
import com.example.ui.theme.AureviaElectricBlue
import com.example.ui.theme.AureviaElectricBlueBright
import com.example.ui.theme.AureviaSuccess
import com.example.ui.theme.AureviaViolet
import com.example.ui.theme.AureviaWarning

@Composable
fun SendFilesScreen(
    selectedFiles: List<FileSelectionItem>,
    filteredFiles: List<FileSelectionItem>,
    selectedCategory: FileCategory?,
    pairedTarget: PairedTarget?,
    connectionStatus: ConnectionStatusInfo,
    activeTransfers: List<ActiveTransferItem> = emptyList(),
    onAddFiles: (List<Uri>) -> Unit,
    onAddFolder: (Uri) -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearFiles: () -> Unit,
    onSelectCategory: (FileCategory?) -> Unit,
    onOpenDiscoverOrQr: () -> Unit,
    onSendNow: () -> Unit,
    onPauseTransfer: (String) -> Unit = {},
    onRetryTransfer: (String) -> Unit = {},
    onCancelTransfer: (String) -> Unit = {},
    onClearFinishedTransfers: () -> Unit = {},
    onPickerUnavailable: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50),
        onResult = { uris -> if (uris.isNotEmpty()) onAddFiles(uris) }
    )
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris -> if (uris.isNotEmpty()) onAddFiles(uris) }
    )
    val docsPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris -> if (uris.isNotEmpty()) onAddFiles(uris) }
    )
    val apkAndAllPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris -> if (uris.isNotEmpty()) onAddFiles(uris) }
    )
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { treeUri -> treeUri?.let(onAddFolder) }
    )

    val targetHost = pairedTarget?.hostIp ?: connectionStatus.groupOwnerAddress
    val targetLabel = pairedTarget?.deviceName ?: connectionStatus.connectedPeerName ?: targetHost
    val totalSize = selectedFiles.sumOf { it.sizeBytes }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                SectionHeader(
                    title = "Send Files",
                    subtitle = "Stream directly from storage with zero RAM buffering"
                )
            }

            // Recipient Pill
            item {
                Surface(
                    onClick = onOpenDiscoverOrQr,
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("select_recipient_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "RECIPIENT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = targetLabel ?: "Tap to pair or scan QR",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (targetHost != null) AureviaSuccess else MaterialTheme.colorScheme.onSurface
                            )
                            if (targetHost != null) {
                                Text(
                                    text = "$targetHost:${pairedTarget?.port ?: 48820}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = "Pair device",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (activeTransfers.isNotEmpty()) {
                item {
                    TransferStreamVisualizerCard(
                        transfers = activeTransfers,
                        onClearFinished = onClearFinishedTransfers
                    )
                }
                items(activeTransfers, key = { "send_${it.transferId}" }) { transfer ->
                    ActiveTransferCard(
                        item = transfer,
                        onPause = onPauseTransfer,
                        onRetry = onRetryTransfer,
                        onCancel = onCancelTransfer
                    )
                }
            }

            // Category Picker Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PickerSourceTile(
                            icon = Icons.Default.PhotoLibrary,
                            accent = AureviaElectricBlue,
                            label = "Photos & Video",
                            onClick = {
                                runCatching {
                                    mediaPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                }.onFailure { onPickerUnavailable("Media picker unavailable on this device") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_media_button")
                        )
                        PickerSourceTile(
                            icon = Icons.Default.AudioFile,
                            accent = AureviaSuccess,
                            label = "Audio",
                            onClick = {
                                runCatching { audioPickerLauncher.launch(arrayOf("audio/*")) }
                                    .onFailure { onPickerUnavailable("File picker unavailable on this device") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_audio_button")
                        )
                        PickerSourceTile(
                            icon = Icons.Default.Description,
                            accent = AureviaElectricBlueBright,
                            label = "Documents",
                            onClick = {
                                runCatching {
                                    docsPickerLauncher.launch(
                                        arrayOf(
                                            "application/pdf",
                                            "text/*",
                                            "application/msword",
                                            "application/vnd.openxmlformats-officedocument.*"
                                        )
                                    )
                                }.onFailure { onPickerUnavailable("Document picker unavailable on this device") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_docs_button")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PickerSourceTile(
                            icon = Icons.Default.Android,
                            accent = AureviaWarning,
                            label = "APK Files",
                            onClick = {
                                runCatching {
                                    apkAndAllPickerLauncher.launch(
                                        arrayOf("application/vnd.android.package-archive", "*/*")
                                    )
                                }.onFailure { onPickerUnavailable("File picker unavailable on this device") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_apk_button")
                        )
                        PickerSourceTile(
                            icon = Icons.Default.FolderOpen,
                            accent = AureviaViolet,
                            label = "All Files",
                            onClick = {
                                runCatching { apkAndAllPickerLauncher.launch(arrayOf("*/*")) }
                                    .onFailure { onPickerUnavailable("File picker unavailable on this device") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_all_files_button")
                        )
                        PickerSourceTile(
                            icon = Icons.Default.CreateNewFolder,
                            accent = AureviaElectricBlue,
                            label = "Folder",
                            onClick = {
                                runCatching { folderPickerLauncher.launch(null) }
                                    .onFailure { onPickerUnavailable("Folder picker unavailable on this device") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_folder_button")
                        )
                    }
                }
            }

            if (selectedFiles.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Queue (${selectedFiles.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(onClick = onClearFiles) {
                            Text("Clear All")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("All (${selectedFiles.size})") }
                        )
                        FileCategory.entries.forEach { cat ->
                            val count = selectedFiles.count { it.category == cat }
                            if (count > 0) {
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) },
                                    label = { Text("${cat.label} ($count)") }
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            filteredFiles.forEachIndexed { idx, file ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                }
                                SelectedFileRow(
                                    item = file,
                                    onRemove = { onRemoveFile(file.id) }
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
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.InsertDriveFile,
                                contentDescription = "Empty queue",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "No files selected yet",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Choose a file category or folder above to queue files.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Bottom Transfer Dock
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${selectedFiles.size} file(s) ready",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = Formatters.formatBytes(totalSize),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = onSendNow,
                    enabled = selectedFiles.isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("start_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Transfer Now")
                }
            }
        }
    }
}

@Composable
private fun PickerSourceTile(
    icon: ImageVector,
    accent: Color,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.height(86.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SelectedFileRow(
    item: FileSelectionItem,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (item.category == FileCategory.IMAGE || item.category == FileCategory.VIDEO) {
            AsyncImage(
                model = item.uri,
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(42.dp)
                    .clip(MaterialTheme.shapes.small)
            )
        } else {
            FileTypeAvatar(fileName = item.displayName, mimeType = item.mimeType)
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${Formatters.formatBytes(item.sizeBytes)} • ${item.category.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = onRemove,
            modifier = Modifier.testTag("remove_file_button_${item.id}")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove ${item.displayName}",
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
