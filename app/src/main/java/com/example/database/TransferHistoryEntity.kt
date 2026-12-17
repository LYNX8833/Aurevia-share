package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.TransferDirection
import com.example.domain.model.TransferStatus

@Entity(tableName = "transfer_history")
data class TransferHistoryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val bytesTransferred: Long,
    val direction: String,
    val status: String,
    val peerName: String,
    val sha256: String,
    val averageSpeedMbPerSec: Double,
    val localFilePath: String?,
    val errorMessage: String?,
    val timestampMs: Long
) {
    fun directionEnum(): TransferDirection =
        runCatching { TransferDirection.valueOf(direction) }.getOrDefault(TransferDirection.SEND)

    fun statusEnum(): TransferStatus =
        runCatching { TransferStatus.valueOf(status) }.getOrDefault(TransferStatus.FAILED)
}
