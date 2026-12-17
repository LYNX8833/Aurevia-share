package com.example

import com.example.domain.model.ActiveTransferItem
import com.example.domain.model.TransferDirection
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
    fun `formatters output accurate byte sizes speeds and eta`() {
        assertEquals("0 B", Formatters.formatBytes(0L))
        assertEquals("1.0 MB", Formatters.formatBytes(1024L * 1024L))
        assertEquals("12.50 MB/s", Formatters.formatSpeed(12.5))
        assertEquals("45s", Formatters.formatEta(45L))
        assertEquals("2m 5s", Formatters.formatEta(125L))
    }
}
