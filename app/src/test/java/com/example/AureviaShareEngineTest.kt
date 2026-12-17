package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.database.AureviaDatabase
import com.example.database.RoomTransferHistoryRepository
import com.example.domain.model.FileCategory
import com.example.domain.model.FileSelectionItem
import com.example.domain.model.QrPairingPayload
import com.example.domain.model.TransferStatus
import com.example.security.DefaultSecurityManager
import com.example.settings.DataStoreSettingsRepository
import com.example.storage.AndroidStorageRepository
import com.example.transfer.TcpTransferEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AureviaShareEngineTest {

    @Test
    fun `app name and security manager sanitization and QR codec work`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Aurevia Share", context.getString(R.string.app_name))

        val security = DefaultSecurityManager(context)
        assertEquals("evil.apk", security.sanitizeFileName("../../etc/evil.apk"))
        assertEquals("payload.bin", security.sanitizeFileName("dir\\sub\\payload.bin"))

        val token = security.rotateActiveSessionToken()
        assertTrue(security.verifySessionToken(token))
        assertFalse(security.verifySessionToken("invalid_token"))

        val payload = QrPairingPayload(
            deviceName = "Pixel Test",
            deviceId = security.getLocalDeviceId(),
            hostIp = "192.168.49.1",
            port = 48820,
            sessionToken = token,
            expiresAtEpochMs = System.currentTimeMillis() + 60_000L
        )
        val encoded = security.encodeQrPayload(payload)
        val decoded = security.decodeQrPayload(encoded)
        assertNotNull(decoded)
        assertEquals(payload.hostIp, decoded!!.hostIp)
        assertEquals(payload.port, decoded.port)
        assertEquals(payload.sessionToken, decoded.sessionToken)
        assertFalse(security.isQrPayloadExpired(decoded))
    }

    @Test
    fun `real TCP loopback transfer streams file and verifies SHA-256`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val security = DefaultSecurityManager(context)
        val db = AureviaDatabase.getInstance(context)
        val historyRepo = RoomTransferHistoryRepository(db.transferHistoryDao())
        historyRepo.clearHistory()
        val settingsRepo = DataStoreSettingsRepository(context)
        val storageRepo = AndroidStorageRepository(context, security)

        val sourceFile = File(context.cacheDir, "aurevia_loopback_test.bin")
        val payloadBytes = Random(42).nextBytes(512 * 1024) // 512 KB binary payload
        sourceFile.writeBytes(payloadBytes)
        val expectedSha = MessageDigest.getInstance("SHA-256")
            .digest(payloadBytes)
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedSha, security.computeSha256(ByteArrayInputStream(payloadBytes)))

        val receiverEngine = TcpTransferEngine(security, storageRepo, historyRepo, settingsRepo)
        val senderEngine = TcpTransferEngine(security, storageRepo, historyRepo, settingsRepo)

        try {
            receiverEngine.startServer(preferredPort = 0)
            var waitAttempts = 0
            while (!receiverEngine.isServerRunning.value && waitAttempts < 40) {
                delay(50)
                waitAttempts++
            }
            assertTrue("Receiver TCP server failed to start", receiverEngine.isServerRunning.value)
            val port = receiverEngine.listeningPort.value
            val token = security.rotateActiveSessionToken()

            val selection = FileSelectionItem(
                id = "test-item-1",
                uri = Uri.fromFile(sourceFile),
                displayName = "aurevia_loopback_test.bin",
                sizeBytes = payloadBytes.size.toLong(),
                mimeType = "application/octet-stream",
                category = FileCategory.OTHER
            )

            val sessionId = senderEngine.sendFiles(
                files = listOf(selection),
                targetHost = "127.0.0.1",
                targetPort = port,
                peerName = "Local Receiver",
                sessionToken = token
            )

            // Wait for incoming request on receiver and approve it explicitly
            var reqAttempts = 0
            while (receiverEngine.incomingRequests.value.isEmpty() && reqAttempts < 80) {
                delay(50)
                reqAttempts++
            }
            val incoming = receiverEngine.incomingRequests.value.firstOrNull { it.sessionId == sessionId }
            assertNotNull("Expected incoming request on receiver", incoming)
            assertTrue("Expected verified QR token", incoming!!.tokenVerified)

            receiverEngine.respondToIncomingRequest(sessionId, accept = true, trustSender = false)

            // Wait for sender & receiver transfer completion
            var transferAttempts = 0
            while (transferAttempts < 120) {
                val sendStatus = senderEngine.activeTransfers.value.firstOrNull()?.status
                val recvStatus = receiverEngine.activeTransfers.value.firstOrNull()?.status
                if (sendStatus == TransferStatus.COMPLETED && recvStatus == TransferStatus.COMPLETED) {
                    break
                }
                delay(50)
                transferAttempts++
            }

            val finalSend = senderEngine.activeTransfers.value.firstOrNull()
            val finalRecv = receiverEngine.activeTransfers.value.firstOrNull()
            assertNotNull(finalSend)
            assertNotNull(finalRecv)
            assertEquals(TransferStatus.COMPLETED, finalSend!!.status)
            assertEquals(TransferStatus.COMPLETED, finalRecv!!.status)
            assertEquals(expectedSha, finalRecv.verifiedSha256)

            val savedPath = finalRecv.localFilePath
            assertNotNull(savedPath)
            val savedFile = File(savedPath!!)
            assertTrue(savedFile.exists())
            assertEquals(payloadBytes.size.toLong(), savedFile.length())

            val history = historyRepo.allHistory.first()
            assertTrue("Expected transfer persisted in Room history", history.isNotEmpty())
        } finally {
            senderEngine.stopServer()
            receiverEngine.stopServer()
            sourceFile.delete()
        }
    }
}
