package com.example.database

import com.example.domain.model.ActiveTransferItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

interface TransferHistoryRepository {
    val allHistory: Flow<List<TransferHistoryEntity>>
    fun recentHistory(limit: Int = 5): Flow<List<TransferHistoryEntity>>
    suspend fun recordTransfer(item: ActiveTransferItem, averageSpeedMbPerSec: Double)
    suspend fun deleteRecord(id: String)
    suspend fun clearHistory()
}

class RoomTransferHistoryRepository(
    private val dao: TransferHistoryDao
) : TransferHistoryRepository {

    override val allHistory: Flow<List<TransferHistoryEntity>> = dao.observeAll()
        .catch { emit(emptyList()) }

    override fun recentHistory(limit: Int): Flow<List<TransferHistoryEntity>> = dao.observeRecent(limit)
        .catch { emit(emptyList()) }

    override suspend fun recordTransfer(item: ActiveTransferItem, averageSpeedMbPerSec: Double) {
        runCatching {
            dao.upsert(
                TransferHistoryEntity(
                    id = item.transferId,
                    sessionId = item.sessionId,
                    fileName = item.fileName,
                    mimeType = item.mimeType,
                    totalBytes = item.totalBytes,
                    bytesTransferred = item.bytesTransferred,
                    direction = item.direction.name,
                    status = item.status.name,
                    peerName = item.peerName,
                    sha256 = item.verifiedSha256.ifBlank { item.expectedSha256 },
                    averageSpeedMbPerSec = averageSpeedMbPerSec,
                    localFilePath = item.localFilePath,
                    errorMessage = item.errorMessage,
                    timestampMs = System.currentTimeMillis()
                )
            )
        }
    }

    override suspend fun deleteRecord(id: String) {
        runCatching { dao.deleteById(id) }
    }

    override suspend fun clearHistory() {
        runCatching { dao.clearAll() }
    }
}
