package com.example

import com.example.database.TransferHistoryEntity
import com.example.domain.model.ActiveTransferItem
import com.example.domain.model.TransferDirection
import com.example.domain.model.TransferStatus
import com.example.presentation.Formatters
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `active transfer item computes progress fraction and MB per sec accurately`() {
        val item = ActiveTransferItem(
            transferId = "tx-1",
            sessionId = "sess-1",
            fileName = "backup.tar",
            mimeType = "application/x-tar",
            totalBytes = 10L * 1024L * 1024L,
            bytesTransferred = 5L * 1024L * 1024L,
            speedBytesPerSec = 4.0 * 1024.0 * 1024.0,
            etaSeconds = 1L,
            direction = TransferDirection.SEND,
            peerName = "Receiver"
        )
        assertEquals(0.5f, item.progressFraction, 0.001f)
        assertEquals(4.0, item.speedMbPerSec, 0.001)
    }

    @Test
    fun `active transfer item handles zero total bytes safely`() {
        val emptyItem = ActiveTransferItem(
            transferId = "tx-0",
            sessionId = "sess-0",
            fileName = "empty.txt",
            mimeType = "text/plain",
            totalBytes = 0L,
            bytesTransferred = 0L,
            direction = TransferDirection.RECEIVE,
            peerName = "Sender"
        )
        assertEquals(0f, emptyItem.progressFraction, 0.0001f)
    }

    @Test
    fun `history entity falls back safely on unknown enum strings`() {
        val corrupted = TransferHistoryEntity(
            id = "h-1",
            sessionId = "s-1",
            fileName = "doc.pdf",
            mimeType = "application/pdf",
            totalBytes = 100L,
            bytesTransferred = 50L,
            direction = "UNKNOWN_DIR",
            status = "UNKNOWN_STATUS",
            peerName = "Peer",
            sha256 = "",
            averageSpeedMbPerSec = 0.0,
            localFilePath = null,
            errorMessage = null,
            timestampMs = 0L
        )
        assertEquals(TransferDirection.SEND, corrupted.directionEnum())
        assertEquals(TransferStatus.FAILED, corrupted.statusEnum())
    }

    @Test
    fun `formatters output accurate byte sizes speeds and eta`() {
        assertEquals("0 B", Formatters.formatBytes(0L))
        assertEquals("1.0 MB", Formatters.formatBytes(1024L * 1024L))
        assertEquals("12.50 MB/s", Formatters.formatSpeed(12.5))
        assertEquals("--", Formatters.formatEta(-1L))
        assertEquals("45s", Formatters.formatEta(45L))
        assertEquals("2m 5s", Formatters.formatEta(125L))
        assertEquals("1h 2m", Formatters.formatEta(3720L))
    }

    @Test
    fun `estimateEtaSeconds rounds fractional seconds up and guards stalled speeds`() {
        assertEquals(0L, Formatters.estimateEtaSeconds(remainingBytes = 0L, bytesPerSec = 1024.0))
        assertEquals(-1L, Formatters.estimateEtaSeconds(remainingBytes = 10_000L, bytesPerSec = 0.0))
        assertEquals(1L, Formatters.estimateEtaSeconds(remainingBytes = 500L, bytesPerSec = 1024.0))
        assertEquals(3L, Formatters.estimateEtaSeconds(remainingBytes = 2_500L, bytesPerSec = 1000.0))
    }

    @Test
    fun `computeBatchEtaSeconds aggregates remaining bytes and active speeds`() {
        val transfers = listOf(
            ActiveTransferItem(
                transferId = "tx-a",
                sessionId = "s-1",
                fileName = "video.mp4",
                mimeType = "video/mp4",
                totalBytes = 20L * 1024L * 1024L,
                bytesTransferred = 10L * 1024L * 1024L,
                speedBytesPerSec = 2.0 * 1024.0 * 1024.0,
                status = TransferStatus.IN_PROGRESS,
                direction = TransferDirection.SEND,
                peerName = "Receiver"
            ),
            ActiveTransferItem(
                transferId = "tx-b",
                sessionId = "s-1",
                fileName = "archive.zip",
                mimeType = "application/zip",
                totalBytes = 10L * 1024L * 1024L,
                bytesTransferred = 0L,
                speedBytesPerSec = 0.0,
                status = TransferStatus.QUEUED,
                direction = TransferDirection.SEND,
                peerName = "Receiver"
            ),
            ActiveTransferItem(
                transferId = "tx-c",
                sessionId = "s-1",
                fileName = "done.png",
                mimeType = "image/png",
                totalBytes = 5L * 1024L * 1024L,
                bytesTransferred = 5L * 1024L * 1024L,
                speedBytesPerSec = 5.0 * 1024.0 * 1024.0,
                status = TransferStatus.COMPLETED,
                direction = TransferDirection.SEND,
                peerName = "Receiver"
            )
        )
        // Remaining active bytes = 10 MB + 10 MB = 20 MB; aggregate speed = 2 MB/s -> ETA = 10s
        assertEquals(10L, Formatters.computeBatchEtaSeconds(transfers))
    }
}
