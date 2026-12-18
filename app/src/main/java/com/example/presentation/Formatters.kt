package com.example.presentation

import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object Formatters {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return String.format(Locale.US, if (digitGroups == 0) "%.0f %s" else "%.1f %s", value, units[digitGroups])
    }

    fun formatSpeed(mbPerSec: Double): String {
        if (mbPerSec <= 0.0) return "0.0 MB/s"
        return String.format(Locale.US, "%.2f MB/s", mbPerSec)
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return "--"
        if (seconds < 60L) return "${seconds}s"
        val mins = seconds / 60L
        val remSec = seconds % 60L
        if (mins < 60L) return "${mins}m ${remSec}s"
        val hours = mins / 60L
        val remMin = mins % 60L
        return "${hours}h ${remMin}m"
    }

    fun estimateEtaSeconds(remainingBytes: Long, bytesPerSec: Double): Long {
        if (remainingBytes <= 0L) return 0L
        if (bytesPerSec <= 1.0) return -1L
        return kotlin.math.ceil(remainingBytes.toDouble() / bytesPerSec)
            .toLong()
            .coerceAtLeast(1L)
    }

    fun computeBatchEtaSeconds(transfers: List<com.example.domain.model.ActiveTransferItem>): Long {
        val activeItems = transfers.filter {
            it.status == com.example.domain.model.TransferStatus.IN_PROGRESS ||
                it.status == com.example.domain.model.TransferStatus.QUEUED ||
                it.status == com.example.domain.model.TransferStatus.AWAITING_APPROVAL ||
                it.status == com.example.domain.model.TransferStatus.VERIFYING
        }
        if (activeItems.isEmpty()) return -1L
        val remainingBytes = activeItems.sumOf { (it.totalBytes - it.bytesTransferred).coerceAtLeast(0L) }
        if (remainingBytes == 0L) return 0L
        val totalSpeedBytesPerSec = activeItems
            .filter { it.status == com.example.domain.model.TransferStatus.IN_PROGRESS }
            .sumOf { it.speedBytesPerSec }
        return estimateEtaSeconds(remainingBytes, totalSpeedBytesPerSec)
    }

    fun formatTimestamp(timestampMs: Long): String {
        val formatter = java.text.SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
        return formatter.format(java.util.Date(timestampMs))
    }
}
