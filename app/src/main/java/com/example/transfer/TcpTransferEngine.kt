package com.example.transfer

import com.example.database.TransferHistoryRepository
import com.example.domain.model.ActiveTransferItem
import com.example.domain.model.FileSelectionItem
import com.example.domain.model.IncomingFileManifest
import com.example.domain.model.IncomingTransferRequest
import com.example.domain.model.TransferDirection
import com.example.domain.model.TransferStatus
import com.example.networking.TcpProtocol
import com.example.presentation.Formatters
import com.example.security.SecurityManager
import com.example.settings.SettingsRepository
import com.example.storage.StorageRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

interface TransferEngine {
    val activeTransfers: StateFlow<List<ActiveTransferItem>>
    val incomingRequests: StateFlow<List<IncomingTransferRequest>>
    val isServerRunning: StateFlow<Boolean>
    val listeningPort: StateFlow<Int>

    fun startServer(preferredPort: Int = TcpProtocol.DEFAULT_PORT)
    fun stopServer()
    fun respondToIncomingRequest(sessionId: String, accept: Boolean, trustSender: Boolean = false)
    fun sendFiles(
        files: List<FileSelectionItem>,
        targetHost: String,
        targetPort: Int,
        peerName: String,
        sessionToken: String
    ): String
    fun retryTransfer(transferId: String)
    fun pauseTransfer(transferId: String)
    fun cancelTransfer(transferId: String)
    fun clearFinishedTransfers()
}

private data class ApprovedReceiveSession(
    val sessionId: String,
    val sessionToken: String,
    val senderName: String,
    val filesById: Map<String, IncomingFileManifest>,
    val destinationTreeUri: String?
)

class TcpTransferEngine(
    private val securityManager: SecurityManager,
    private val storageRepository: StorageRepository,
    private val historyRepository: TransferHistoryRepository,
    private val settingsRepository: SettingsRepository
) : TransferEngine {

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private val _activeTransfers = MutableStateFlow<List<ActiveTransferItem>>(emptyList())
    override val activeTransfers: StateFlow<List<ActiveTransferItem>> = _activeTransfers.asStateFlow()

    private val _incomingRequests = MutableStateFlow<List<IncomingTransferRequest>>(emptyList())
    override val incomingRequests: StateFlow<List<IncomingTransferRequest>> = _incomingRequests.asStateFlow()

    private val _isServerRunning = MutableStateFlow(false)
    override val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

    private val _listeningPort = MutableStateFlow(TcpProtocol.DEFAULT_PORT)
    override val listeningPort: StateFlow<Int> = _listeningPort.asStateFlow()

    private val serverLock = Any()
    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var acceptJob: Job? = null

    private val pendingApprovals = ConcurrentHashMap<String, CompletableDeferred<Pair<Boolean, Boolean>>>()
    private val approvedReceiveSessions = ConcurrentHashMap<String, ApprovedReceiveSession>()
    private val activeSockets = ConcurrentHashMap<String, Socket>()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val userPausedIds = ConcurrentHashMap.newKeySet<String>()
    private val userCancelledIds = ConcurrentHashMap.newKeySet<String>()
    private val sendItemsCache = ConcurrentHashMap<String, ActiveTransferItem>()

    private val transferListMutex = kotlinx.coroutines.sync.Mutex()

    override fun startServer(preferredPort: Int) {
        synchronized(serverLock) {
            if (_isServerRunning.value || acceptJob?.isActive == true) return
            acceptJob = engineScope.launch {
                var socket: ServerSocket? = null
                try {
                    val safePort = if (preferredPort in 0..65535) preferredPort else TcpProtocol.DEFAULT_PORT
                    socket = runCatching { ServerSocket(safePort) }
                        .getOrElse { ServerSocket(0) }
                    synchronized(serverLock) {
                        serverSocket = socket
                    }
                    _listeningPort.value = socket.localPort
                    _isServerRunning.value = true

                    while (!socket.isClosed) {
                        val client = socket.accept()
                        engineScope.launch { handleIncomingSocket(client) }
                    }
                } catch (_: Exception) {
                    // Server socket closed or failed to bind
                } finally {
                    runCatching { socket?.close() }
                    synchronized(serverLock) {
                        if (serverSocket === socket) {
                            serverSocket = null
                            _isServerRunning.value = false
                        }
                    }
                }
            }
        }
    }

    override fun stopServer() {
        synchronized(serverLock) {
            runCatching { serverSocket?.close() }
            serverSocket = null
            acceptJob?.cancel()
            acceptJob = null
            _isServerRunning.value = false
        }
    }

    override fun respondToIncomingRequest(sessionId: String, accept: Boolean, trustSender: Boolean) {
        pendingApprovals.remove(sessionId)?.complete(accept to trustSender)
        _incomingRequests.update { list -> list.filterNot { it.sessionId == sessionId } }
    }

    private suspend fun handleIncomingSocket(client: Socket) {
        try {
            client.tcpNoDelay = true
            client.soTimeout = 45_000
            client.receiveBufferSize = TcpProtocol.STREAM_BUFFER_SIZE * 2
            val input = DataInputStream(BufferedInputStream(client.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(client.getOutputStream()))
            val frame = TcpProtocol.readJsonFrame(input)
            when (frame.optString("type")) {
                TcpProtocol.TYPE_HANDSHAKE -> handleIncomingHandshake(client, frame, output)
                TcpProtocol.TYPE_DATA -> handleIncomingDataStream(client, frame, input, output)
                TcpProtocol.TYPE_CANCEL -> handleIncomingCancel(frame)
                else -> client.close()
            }
        } catch (_: Exception) {
            runCatching { client.close() }
        }
    }

    private suspend fun handleIncomingHandshake(
        client: Socket,
        frame: JSONObject,
        output: DataOutputStream
    ) {
        val protocol = frame.optString("protocol")
        if (protocol != TcpProtocol.PROTOCOL_VERSION) {
            TcpProtocol.writeJsonFrame(
                output,
                JSONObject().put("accepted", false).put("reason", "Protocol mismatch")
            )
            client.close()
            return
        }

        val sessionId = frame.optString("sessionId").takeIf { it.isNotBlank() }
        val rawFiles = TcpProtocol.parseFilesArray(frame.optJSONArray("files"))
        if (sessionId == null || rawFiles.isEmpty()) {
            TcpProtocol.writeJsonFrame(
                output,
                JSONObject().put("accepted", false).put("reason", "Malformed transfer handshake")
            )
            client.close()
            return
        }

        val candidateToken = frame.optString("sessionToken", "")
        val senderName = frame.optString("senderName", "Unknown Device").ifBlank { "Unknown Device" }
        val senderDeviceId = frame.optString("senderDeviceId", "")
        val totalBytes = frame.optLong("totalBytes", 0L).coerceAtLeast(0L)
        val sanitizedFiles = rawFiles.map {
            it.copy(fileName = securityManager.sanitizeFileName(it.fileName))
        }

        val settings = runCatching { settingsRepository.settings.first() }.getOrNull()
        val tokenVerified = securityManager.verifySessionToken(candidateToken)
        val isTrusted = senderDeviceId.isNotBlank() && (settings?.trustedDeviceIds?.contains(senderDeviceId) == true)

        val acceptedPair: Pair<Boolean, Boolean> = if (tokenVerified && isTrusted && settings?.autoAcceptTrustedDevices == true) {
            true to true
        } else {
            val deferred = CompletableDeferred<Pair<Boolean, Boolean>>()
            pendingApprovals[sessionId] = deferred
            val request = IncomingTransferRequest(
                sessionId = sessionId,
                senderName = senderName,
                senderDeviceId = senderDeviceId,
                sessionToken = candidateToken,
                tokenVerified = tokenVerified,
                isTrustedPeer = isTrusted,
                totalBytes = totalBytes,
                files = sanitizedFiles,
                remoteAddress = client.inetAddress?.hostAddress ?: "unknown"
            )
            _incomingRequests.update { it + request }
            val result = withTimeoutOrNull(90_000L) { deferred.await() }
            pendingApprovals.remove(sessionId)
            _incomingRequests.update { list -> list.filterNot { it.sessionId == sessionId } }
            result ?: (false to false)
        }

        if (!acceptedPair.first) {
            TcpProtocol.writeJsonFrame(
                output,
                JSONObject().put("accepted", false).put("reason", "Transfer declined by recipient")
            )
            client.close()
            return
        }

        if (acceptedPair.second && senderDeviceId.isNotBlank()) {
            runCatching { settingsRepository.addTrustedDevice(senderDeviceId) }
        }

        // Generate or adopt a verified session token scoped to this approved session
        val effectiveSessionToken = if (tokenVerified) candidateToken else securityManager.generateSessionToken()
        approvedReceiveSessions[sessionId] = ApprovedReceiveSession(
            sessionId = sessionId,
            sessionToken = effectiveSessionToken,
            senderName = senderName,
            filesById = sanitizedFiles.associateBy { it.transferId },
            destinationTreeUri = settings?.downloadTreeUri
        )

        val resumeOffsets = JSONObject()
        for (manifest in sanitizedFiles) {
            val existing = storageRepository.getExistingStagingBytes(
                transferId = manifest.transferId,
                sanitizedName = manifest.fileName,
                sha256Prefix = manifest.sha256
            )
            val validResume = if (existing in 1 until manifest.sizeBytes) existing else 0L
            resumeOffsets.put(manifest.transferId, validResume)

            upsertTransferItem(
                ActiveTransferItem(
                    transferId = manifest.transferId,
                    sessionId = sessionId,
                    fileName = manifest.fileName,
                    mimeType = manifest.mimeType,
                    totalBytes = manifest.sizeBytes,
                    bytesTransferred = validResume,
                    status = TransferStatus.QUEUED,
                    direction = TransferDirection.RECEIVE,
                    peerName = senderName,
                    expectedSha256 = manifest.sha256
                )
            )
        }

        TcpProtocol.writeJsonFrame(
            output,
            JSONObject().apply {
                put("accepted", true)
                put("sessionToken", effectiveSessionToken)
                put("resumeOffsets", resumeOffsets)
            }
        )
        client.close()
    }

    private suspend fun handleIncomingDataStream(
        client: Socket,
        frame: JSONObject,
        input: DataInputStream,
        output: DataOutputStream
    ) {
        val sessionId = frame.optString("sessionId")
        val token = frame.optString("sessionToken")
        val transferId = frame.optString("transferId")
        val offset = frame.optLong("offset", 0L).coerceAtLeast(0L)

        val session = approvedReceiveSessions[sessionId]
        if (session == null || !com.example.security.DefaultSecurityManager.constantTimeEquals(session.sessionToken, token)) {
            TcpProtocol.writeJsonFrame(
                output,
                JSONObject().put("verified", false).put("error", "Unauthorized session")
            )
            client.close()
            return
        }

        val manifest = session.filesById[transferId]
        if (manifest == null) {
            TcpProtocol.writeJsonFrame(
                output,
                JSONObject().put("verified", false).put("error", "Unknown transferId")
            )
            client.close()
            return
        }

        activeSockets[transferId] = client
        userCancelledIds.remove(transferId)
        userPausedIds.remove(transferId)

        val stagingFile = storageRepository.getStagingFile(
            transferId = manifest.transferId,
            sanitizedName = manifest.fileName,
            sha256Prefix = manifest.sha256
        )
        runCatching { stagingFile.parentFile?.mkdirs() }

        var totalWritten = offset
        val startNs = System.nanoTime()
        var lastTickNs = startNs
        var bytesSinceTick = 0L
        var smoothedSpeed = 0.0

        try {
            updateTransfer(transferId) {
                it.copy(
                    status = TransferStatus.IN_PROGRESS,
                    bytesTransferred = offset,
                    speedBytesPerSec = 0.0,
                    etaSeconds = -1L,
                    errorMessage = null
                )
            }

            RandomAccessFile(stagingFile, "rw").use { raf ->
                if (offset <= raf.length()) {
                    raf.setLength(offset)
                    raf.seek(offset)
                } else {
                    totalWritten = 0L
                    raf.setLength(0L)
                    raf.seek(0L)
                }

                val buffer = ByteArray(TcpProtocol.STREAM_BUFFER_SIZE)
                while (totalWritten < manifest.sizeBytes) {
                    if (userCancelledIds.contains(transferId)) {
                        throw CancellationException("Transfer cancelled")
                    }
                    val remaining = manifest.sizeBytes - totalWritten
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = input.read(buffer, 0, toRead)
                    if (read == -1) {
                        throw EOFException("Stream ended prematurely at $totalWritten / ${manifest.sizeBytes}")
                    }
                    raf.write(buffer, 0, read)
                    totalWritten += read
                    bytesSinceTick += read

                    val nowNs = System.nanoTime()
                    val elapsedNs = nowNs - lastTickNs
                    if (elapsedNs >= 250_000_000L || totalWritten >= manifest.sizeBytes) {
                        val secs = max(elapsedNs / 1_000_000_000.0, 0.001)
                        val instantSpeed = bytesSinceTick / secs
                        smoothedSpeed = if (smoothedSpeed <= 0.0) instantSpeed else (0.4 * instantSpeed + 0.6 * smoothedSpeed)
                        val eta = Formatters.estimateEtaSeconds(
                            remainingBytes = (manifest.sizeBytes - totalWritten).coerceAtLeast(0L),
                            bytesPerSec = smoothedSpeed
                        )

                        updateTransfer(transferId) {
                            it.copy(
                                bytesTransferred = totalWritten,
                                speedBytesPerSec = smoothedSpeed,
                                etaSeconds = eta
                            )
                        }
                        lastTickNs = nowNs
                        bytesSinceTick = 0L
                    }
                }
            }

            updateTransfer(transferId) {
                it.copy(
                    status = TransferStatus.VERIFYING,
                    bytesTransferred = manifest.sizeBytes,
                    etaSeconds = 0L
                )
            }

            val (verified, actualSha) = storageRepository.verifyStagingFileSha256(
                stagingFile = stagingFile,
                expectedSha256 = manifest.sha256
            )

            if (!verified) {
                storageRepository.deleteStagingFile(stagingFile)
                val failedItem = updateAndGetTransfer(transferId) {
                    it.copy(
                        status = TransferStatus.FAILED,
                        verifiedSha256 = actualSha,
                        errorMessage = "SHA-256 checksum verification failed"
                    )
                }
                if (failedItem != null) {
                    runCatching { historyRepository.recordTransfer(failedItem, 0.0) }
                }
                TcpProtocol.writeJsonFrame(
                    output,
                    JSONObject().put("verified", false).put("error", "SHA-256 checksum mismatch")
                )
                return
            }

            val finalPath = storageRepository.commitStagingFile(
                stagingFile = stagingFile,
                sanitizedName = manifest.fileName,
                mimeType = manifest.mimeType,
                destinationTreeUri = session.destinationTreeUri
            )

            val totalElapsedSec = max((System.nanoTime() - startNs) / 1_000_000_000.0, 0.001)
            val avgMbPerSec = ((manifest.sizeBytes - offset) / totalElapsedSec) / (1024.0 * 1024.0)

            val completedItem = updateAndGetTransfer(transferId) {
                it.copy(
                    status = TransferStatus.COMPLETED,
                    bytesTransferred = manifest.sizeBytes,
                    verifiedSha256 = actualSha,
                    localFilePath = finalPath,
                    speedBytesPerSec = avgMbPerSec * 1024.0 * 1024.0,
                    etaSeconds = 0L
                )
            }
            if (completedItem != null) {
                runCatching { historyRepository.recordTransfer(completedItem, avgMbPerSec) }
            }

            TcpProtocol.writeJsonFrame(
                output,
                JSONObject().put("verified", true).put("sha256", actualSha)
            )
        } catch (_: CancellationException) {
            storageRepository.deleteStagingFile(stagingFile)
            val cancelledItem = updateAndGetTransfer(transferId) {
                it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0.0, etaSeconds = -1L)
            }
            if (cancelledItem != null) runCatching { historyRepository.recordTransfer(cancelledItem, 0.0) }
        } catch (ex: Exception) {
            // Preserve staging .part file on network drop so transfer is resumable!
            val status = if (userCancelledIds.contains(transferId)) {
                storageRepository.deleteStagingFile(stagingFile)
                TransferStatus.CANCELLED
            } else {
                TransferStatus.FAILED
            }
            val item = updateAndGetTransfer(transferId) {
                it.copy(
                    status = status,
                    bytesTransferred = totalWritten,
                    speedBytesPerSec = 0.0,
                    etaSeconds = -1L,
                    errorMessage = if (status == TransferStatus.CANCELLED) null else (ex.message ?: "Connection interrupted")
                )
            }
            if (item != null) runCatching { historyRepository.recordTransfer(item, 0.0) }
        } finally {
            activeSockets.remove(transferId)
            runCatching { client.close() }
        }
    }

    private suspend fun handleIncomingCancel(frame: JSONObject) {
        val transferId = frame.optString("transferId")
        if (transferId.isNotBlank()) {
            userCancelledIds.add(transferId)
            runCatching { activeSockets.remove(transferId)?.close() }
            val item = updateAndGetTransfer(transferId) {
                it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0.0, etaSeconds = -1L)
            }
            if (item != null) runCatching { historyRepository.recordTransfer(item, 0.0) }
        }
    }

    override fun sendFiles(
        files: List<FileSelectionItem>,
        targetHost: String,
        targetPort: Int,
        peerName: String,
        sessionToken: String
    ): String {
        val sessionId = UUID.randomUUID().toString()
        val initialItems = files.map { file ->
            ActiveTransferItem(
                transferId = UUID.randomUUID().toString(),
                sessionId = sessionId,
                fileName = securityManager.sanitizeFileName(file.displayName),
                mimeType = file.mimeType,
                totalBytes = file.sizeBytes,
                status = TransferStatus.AWAITING_APPROVAL,
                direction = TransferDirection.SEND,
                peerName = peerName,
                sourceUri = file.uri,
                hostAddress = targetHost,
                hostPort = targetPort,
                sessionToken = sessionToken
            )
        }

        engineScope.launch {
            for (item in initialItems) {
                sendItemsCache[item.transferId] = item
                upsertTransferItem(item)
            }
            executeSendBatch(
                sessionId = sessionId,
                items = initialItems,
                targetHost = targetHost,
                targetPort = targetPort,
                sessionToken = sessionToken
            )
        }

        return sessionId
    }

    override fun retryTransfer(transferId: String) {
        val cached = _activeTransfers.value.firstOrNull { it.transferId == transferId }
            ?: sendItemsCache[transferId]
            ?: return
        if (cached.direction != TransferDirection.SEND || cached.sourceUri == null) return

        userPausedIds.remove(transferId)
        userCancelledIds.remove(transferId)

        engineScope.launch {
            val resetItem = cached.copy(
                status = TransferStatus.AWAITING_APPROVAL,
                speedBytesPerSec = 0.0,
                etaSeconds = -1L,
                errorMessage = null
            )
            upsertTransferItem(resetItem)
            executeSendBatch(
                sessionId = cached.sessionId,
                items = listOf(resetItem),
                targetHost = cached.hostAddress,
                targetPort = cached.hostPort,
                sessionToken = cached.sessionToken
            )
        }
    }

    private suspend fun executeSendBatch(
        sessionId: String,
        items: List<ActiveTransferItem>,
        targetHost: String,
        targetPort: Int,
        sessionToken: String
    ) {
        val safeHost = targetHost.trim()
        val safePort = if (targetPort in 1..65535) targetPort else TcpProtocol.DEFAULT_PORT
        if (safeHost.isBlank()) {
            for (item in items) {
                val failed = updateAndGetTransfer(item.transferId) {
                    it.copy(status = TransferStatus.FAILED, errorMessage = "Invalid target host address")
                }
                if (failed != null) runCatching { historyRepository.recordTransfer(failed, 0.0) }
            }
            return
        }

        val settings = runCatching { settingsRepository.settings.first() }.getOrNull()
        val concurrencyLimit = (settings?.maxConcurrentTransfers ?: 2).coerceIn(1, 4)

        // Compute SHA-256 digests streaming before handshake
        val manifests = mutableListOf<IncomingFileManifest>()
        val itemsWithHash = mutableListOf<ActiveTransferItem>()

        for (item in items) {
            if (userCancelledIds.contains(item.transferId)) continue
            val uri = item.sourceUri ?: continue
            val sha = runCatching {
                item.expectedSha256.ifBlank { storageRepository.computeFileSha256(uri) }
            }.getOrElse { ex ->
                val failed = updateAndGetTransfer(item.transferId) {
                    it.copy(status = TransferStatus.FAILED, errorMessage = "Failed reading file: ${ex.message}")
                }
                if (failed != null) runCatching { historyRepository.recordTransfer(failed, 0.0) }
                continue
            }
            val updated = item.copy(expectedSha256 = sha)
            sendItemsCache[item.transferId] = updated
            updateTransfer(item.transferId) { it.copy(expectedSha256 = sha) }
            itemsWithHash.add(updated)
            manifests.add(
                IncomingFileManifest(
                    transferId = updated.transferId,
                    fileName = updated.fileName,
                    mimeType = updated.mimeType,
                    sizeBytes = updated.totalBytes,
                    sha256 = sha
                )
            )
        }

        if (manifests.isEmpty()) return

        // Perform handshake on control socket
        val handshakeResponse: JSONObject = try {
            Socket().use { controlSocket ->
                controlSocket.tcpNoDelay = true
                controlSocket.soTimeout = 95_000
                controlSocket.connect(InetSocketAddress(safeHost, safePort), 10_000)
                val out = DataOutputStream(BufferedOutputStream(controlSocket.getOutputStream()))
                val input = DataInputStream(BufferedInputStream(controlSocket.getInputStream()))
                val request = TcpProtocol.buildHandshakeRequest(
                    sessionId = sessionId,
                    sessionToken = sessionToken,
                    senderName = settings?.deviceName ?: "Android Device",
                    senderDeviceId = securityManager.getLocalDeviceId(),
                    files = manifests
                )
                TcpProtocol.writeJsonFrame(out, request)
                TcpProtocol.readJsonFrame(input)
            }
        } catch (ex: Exception) {
            for (item in itemsWithHash) {
                val failed = updateAndGetTransfer(item.transferId) {
                    it.copy(
                        status = TransferStatus.FAILED,
                        errorMessage = "Handshake failed: ${ex.message ?: "Peer unreachable"}"
                    )
                }
                if (failed != null) runCatching { historyRepository.recordTransfer(failed, 0.0) }
            }
            return
        }

        if (!handshakeResponse.optBoolean("accepted", false)) {
            val reason = handshakeResponse.optString("reason", "Transfer rejected")
            for (item in itemsWithHash) {
                val failed = updateAndGetTransfer(item.transferId) {
                    it.copy(status = TransferStatus.FAILED, errorMessage = reason)
                }
                if (failed != null) runCatching { historyRepository.recordTransfer(failed, 0.0) }
            }
            return
        }

        val approvedToken = handshakeResponse.optString("sessionToken", sessionToken)
        val resumeOffsetsJson = handshakeResponse.optJSONObject("resumeOffsets") ?: JSONObject()

        val semaphore = Semaphore(concurrencyLimit)
        supervisorScope {
            itemsWithHash.map { item ->
                async {
                    val job = coroutineContext[Job]
                    if (job != null) activeJobs[item.transferId] = job
                    try {
                        val resumeOffset = resumeOffsetsJson.optLong(item.transferId, 0L).coerceAtLeast(0L)
                        updateTransfer(item.transferId) {
                            it.copy(
                                status = TransferStatus.QUEUED,
                                bytesTransferred = resumeOffset,
                                sessionToken = approvedToken
                            )
                        }
                        semaphore.withPermit {
                            streamSingleFile(
                                item = item.copy(sessionToken = approvedToken),
                                targetHost = safeHost,
                                targetPort = safePort,
                                resumeOffset = resumeOffset
                            )
                        }
                    } finally {
                        activeJobs.remove(item.transferId)
                    }
                }
            }.forEach { deferred ->
                runCatching { deferred.await() }
            }
        }
    }

    private suspend fun streamSingleFile(
        item: ActiveTransferItem,
        targetHost: String,
        targetPort: Int,
        resumeOffset: Long
    ) {
        if (userCancelledIds.contains(item.transferId)) {
            updateTransfer(item.transferId) { it.copy(status = TransferStatus.CANCELLED) }
            return
        }
        val uri = item.sourceUri ?: return

        var bytesSent = resumeOffset
        val startNs = System.nanoTime()
        var lastTickNs = startNs
        var bytesSinceTick = 0L
        var smoothedSpeed = 0.0

        val socket = Socket()
        activeSockets[item.transferId] = socket

        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 45_000
            socket.sendBufferSize = TcpProtocol.STREAM_BUFFER_SIZE * 2
            socket.connect(InetSocketAddress(targetHost, targetPort), 10_000)

            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), TcpProtocol.STREAM_BUFFER_SIZE))
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))

            TcpProtocol.writeJsonFrame(
                out,
                JSONObject().apply {
                    put("type", TcpProtocol.TYPE_DATA)
                    put("sessionId", item.sessionId)
                    put("sessionToken", item.sessionToken)
                    put("transferId", item.transferId)
                    put("offset", resumeOffset)
                }
            )

            updateTransfer(item.transferId) {
                it.copy(
                    status = TransferStatus.IN_PROGRESS,
                    bytesTransferred = resumeOffset,
                    speedBytesPerSec = 0.0,
                    etaSeconds = -1L,
                    errorMessage = null
                )
            }

            storageRepository.openInputStream(uri)?.use { rawStream ->
                val bufferedIn = BufferedInputStream(rawStream, TcpProtocol.STREAM_BUFFER_SIZE)
                if (resumeOffset > 0L) {
                    skipFully(bufferedIn, resumeOffset)
                }
                val buffer = ByteArray(TcpProtocol.STREAM_BUFFER_SIZE)
                while (true) {
                    if (userCancelledIds.contains(item.transferId)) {
                        throw CancellationException("Cancelled by user")
                    }
                    if (userPausedIds.contains(item.transferId)) {
                        throw PausedException()
                    }
                    val read = bufferedIn.read(buffer)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    bytesSent += read
                    bytesSinceTick += read

                    val nowNs = System.nanoTime()
                    val elapsedNs = nowNs - lastTickNs
                    if (elapsedNs >= 250_000_000L || bytesSent >= item.totalBytes) {
                        val secs = max(elapsedNs / 1_000_000_000.0, 0.001)
                        val instantSpeed = bytesSinceTick / secs
                        smoothedSpeed = if (smoothedSpeed <= 0.0) instantSpeed else (0.4 * instantSpeed + 0.6 * smoothedSpeed)
                        val eta = Formatters.estimateEtaSeconds(
                            remainingBytes = (item.totalBytes - bytesSent).coerceAtLeast(0L),
                            bytesPerSec = smoothedSpeed
                        )

                        updateTransfer(item.transferId) {
                            it.copy(
                                bytesTransferred = bytesSent,
                                speedBytesPerSec = smoothedSpeed,
                                etaSeconds = eta
                            )
                        }
                        lastTickNs = nowNs
                        bytesSinceTick = 0L
                    }
                }
                out.flush()
            } ?: throw IOException("Unable to read selected file")

            updateTransfer(item.transferId) {
                it.copy(
                    status = TransferStatus.VERIFYING,
                    bytesTransferred = item.totalBytes,
                    etaSeconds = 0L
                )
            }

            val ack = TcpProtocol.readJsonFrame(input)
            val verified = ack.optBoolean("verified", false)
            if (!verified) {
                val err = ack.optString("error", "Remote SHA-256 verification failed")
                val failedItem = updateAndGetTransfer(item.transferId) {
                    it.copy(status = TransferStatus.FAILED, errorMessage = err, speedBytesPerSec = 0.0)
                }
                if (failedItem != null) runCatching { historyRepository.recordTransfer(failedItem, 0.0) }
                return
            }

            val totalElapsedSec = max((System.nanoTime() - startNs) / 1_000_000_000.0, 0.001)
            val avgMbPerSec = ((item.totalBytes - resumeOffset) / totalElapsedSec) / (1024.0 * 1024.0)

            val completedItem = updateAndGetTransfer(item.transferId) {
                it.copy(
                    status = TransferStatus.COMPLETED,
                    bytesTransferred = item.totalBytes,
                    verifiedSha256 = ack.optString("sha256", item.expectedSha256),
                    speedBytesPerSec = avgMbPerSec * 1024.0 * 1024.0,
                    etaSeconds = 0L
                )
            }
            if (completedItem != null) runCatching { historyRepository.recordTransfer(completedItem, avgMbPerSec) }
        } catch (_: PausedException) {
            updateTransfer(item.transferId) {
                it.copy(
                    status = TransferStatus.PAUSED,
                    bytesTransferred = bytesSent,
                    speedBytesPerSec = 0.0,
                    etaSeconds = -1L,
                    errorMessage = "Paused — tap Resume to continue"
                )
            }
        } catch (_: CancellationException) {
            val cancelled = updateAndGetTransfer(item.transferId) {
                it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0.0, etaSeconds = -1L)
            }
            if (cancelled != null) runCatching { historyRepository.recordTransfer(cancelled, 0.0) }
        } catch (ex: Exception) {
            val status = when {
                userCancelledIds.contains(item.transferId) -> TransferStatus.CANCELLED
                userPausedIds.contains(item.transferId) -> TransferStatus.PAUSED
                else -> TransferStatus.FAILED
            }
            val updated = updateAndGetTransfer(item.transferId) {
                it.copy(
                    status = status,
                    bytesTransferred = bytesSent,
                    speedBytesPerSec = 0.0,
                    etaSeconds = -1L,
                    errorMessage = when (status) {
                        TransferStatus.CANCELLED -> null
                        TransferStatus.PAUSED -> "Paused — tap Resume to continue"
                        else -> ex.message ?: "Connection interrupted (tap Retry to resume)"
                    }
                )
            }
            if (updated != null && status != TransferStatus.PAUSED) {
                runCatching { historyRepository.recordTransfer(updated, 0.0) }
            }
        } finally {
            activeSockets.remove(item.transferId)
            runCatching { socket.close() }
        }
    }

    override fun pauseTransfer(transferId: String) {
        userPausedIds.add(transferId)
        runCatching { activeSockets.remove(transferId)?.close() }
    }

    override fun cancelTransfer(transferId: String) {
        userCancelledIds.add(transferId)
        val item = _activeTransfers.value.firstOrNull { it.transferId == transferId }
        runCatching { activeSockets.remove(transferId)?.close() }
        activeJobs.remove(transferId)?.cancel()

        engineScope.launch {
            if (item != null && item.direction == TransferDirection.SEND && item.hostAddress.isNotBlank()) {
                runCatching {
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress(item.hostAddress, item.hostPort), 2_000)
                        val out = DataOutputStream(sock.getOutputStream())
                        TcpProtocol.writeJsonFrame(
                            out,
                            JSONObject()
                                .put("type", TcpProtocol.TYPE_CANCEL)
                                .put("transferId", transferId)
                        )
                    }
                }
            }
            val cancelled = updateAndGetTransfer(transferId) {
                it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0.0, etaSeconds = -1L)
            }
            if (cancelled != null) runCatching { historyRepository.recordTransfer(cancelled, 0.0) }
        }
    }

    override fun clearFinishedTransfers() {
        _activeTransfers.update { list ->
            list.filter {
                it.status == TransferStatus.IN_PROGRESS ||
                    it.status == TransferStatus.QUEUED ||
                    it.status == TransferStatus.AWAITING_APPROVAL ||
                    it.status == TransferStatus.VERIFYING ||
                    it.status == TransferStatus.PAUSED
            }
        }
    }

    private suspend fun upsertTransferItem(item: ActiveTransferItem) {
        transferListMutex.withLock {
            _activeTransfers.update { list ->
                val idx = list.indexOfFirst { it.transferId == item.transferId }
                if (idx >= 0) {
                    list.toMutableList().apply { set(idx, item) }
                } else {
                    listOf(item) + list
                }
            }
        }
    }

    private suspend fun updateTransfer(
        transferId: String,
        transform: (ActiveTransferItem) -> ActiveTransferItem
    ) {
        transferListMutex.withLock {
            _activeTransfers.update { list ->
                list.map { if (it.transferId == transferId) transform(it) else it }
            }
        }
    }

    private suspend fun updateAndGetTransfer(
        transferId: String,
        transform: (ActiveTransferItem) -> ActiveTransferItem
    ): ActiveTransferItem? {
        var result: ActiveTransferItem? = null
        transferListMutex.withLock {
            _activeTransfers.update { list ->
                list.map {
                    if (it.transferId == transferId) {
                        transform(it).also { updated -> result = updated }
                    } else it
                }
            }
        }
        return result
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val skipBuf = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = input.read(skipBuf, 0, minOf(skipBuf.size.toLong(), remaining).toInt())
                if (read <= 0) throw EOFException("Unexpected EOF while seeking to resume offset")
                remaining -= read
            }
        }
    }

    private class PausedException : Exception()
}
