package com.example.presentation

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AureviaApp
import com.example.AureviaContainer
import com.example.database.TransferHistoryEntity
import com.example.discovery.WifiDirectDiscoveryManager
import com.example.domain.model.ActiveTransferItem
import com.example.domain.model.AppSettings
import com.example.domain.model.AppearanceMode
import com.example.domain.model.ConnectionStatusInfo
import com.example.domain.model.FileCategory
import com.example.domain.model.FileSelectionItem
import com.example.domain.model.IncomingTransferRequest
import com.example.domain.model.PeerDevice
import com.example.domain.model.QrPairingPayload
import com.example.networking.TcpProtocol
import com.example.transfer.TransferForegroundService
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PairedTarget(
    val deviceName: String,
    val deviceId: String,
    val hostIp: String,
    val port: Int,
    val sessionToken: String
)

class AureviaViewModel(application: Application) : AndroidViewModel(application) {

    private val vmExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        _uiMessages.tryEmit(throwable.message ?: "Unexpected background error")
    }

    private val container = (application as? AureviaApp)?.container ?: AureviaContainer(application)
    private val discoveryManager = container.discoveryManager
    private val transferEngine = container.transferEngine
    private val storageRepository = container.storageRepository
    private val historyRepository = container.historyRepository
    private val settingsRepository = container.settingsRepository
    private val securityManager = container.securityManager

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .catch { emit(AppSettings(deviceName = "Android Device")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettings(deviceName = "Android Device")
        )

    val peers: StateFlow<List<PeerDevice>> = discoveryManager.peers
    val connectionStatus: StateFlow<ConnectionStatusInfo> = discoveryManager.connectionStatus
    val activeTransfers: StateFlow<List<ActiveTransferItem>> = transferEngine.activeTransfers
    val incomingRequests: StateFlow<List<IncomingTransferRequest>> = transferEngine.incomingRequests
    val isReceivingServerRunning: StateFlow<Boolean> = transferEngine.isServerRunning
    val listeningPort: StateFlow<Int> = transferEngine.listeningPort

    val allHistory: StateFlow<List<TransferHistoryEntity>> = historyRepository.allHistory
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<TransferHistoryEntity>> = historyRepository.recentHistory(4)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedFiles = MutableStateFlow<List<FileSelectionItem>>(emptyList())
    val selectedFiles: StateFlow<List<FileSelectionItem>> = _selectedFiles.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<FileCategory?>(null)
    val selectedCategoryFilter: StateFlow<FileCategory?> = _selectedCategoryFilter.asStateFlow()

    private val _pairedTarget = MutableStateFlow<PairedTarget?>(null)
    val pairedTarget: StateFlow<PairedTarget?> = _pairedTarget.asStateFlow()

    private val _activeQrPayload = MutableStateFlow<QrPairingPayload?>(null)
    val activeQrPayload: StateFlow<QrPairingPayload?> = _activeQrPayload.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    val filteredSelectedFiles: StateFlow<List<FileSelectionItem>> = combine(
        _selectedFiles,
        _selectedCategoryFilter
    ) { files, filter ->
        if (filter == null) files else files.filter { it.category == filter }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        discoveryManager.register()
        viewModelScope.launch(vmExceptionHandler) {
            discoveryManager.events
                .catch { }
                .collect { msg ->
                    _uiMessages.tryEmit(msg)
                }
        }
        viewModelScope.launch(vmExceptionHandler) {
            combine(connectionStatus, listeningPort) { status, port -> status to port }
                .catch { }
                .collect { (status, port) ->
                    val goIp = status.groupOwnerAddress
                    if (!goIp.isNullOrBlank() && !status.isGroupOwner) {
                        val peerName = status.connectedPeerName ?: "Wi-Fi Direct Host"
                        _pairedTarget.compareAndSet(
                            null,
                            PairedTarget(
                                deviceName = peerName,
                                deviceId = status.connectedPeerAddress.orEmpty(),
                                hostIp = goIp,
                                port = TcpProtocol.DEFAULT_PORT,
                                sessionToken = ""
                            )
                        )
                    }
                    val bestIp = status.localIpAddress
                        ?: WifiDirectDiscoveryManager.resolveLocalIpv4Address()
                        ?: goIp
                    _activeQrPayload.update { current ->
                        current?.copy(
                            hostIp = bestIp ?: current.hostIp,
                            port = port
                        )
                    }
                }
        }
    }

    fun startPeerDiscovery() {
        discoveryManager.startDiscovery()
    }

    fun stopPeerDiscovery() {
        discoveryManager.stopDiscovery()
    }

    fun connectToPeer(address: String) {
        discoveryManager.connectToPeer(address)
    }

    fun disconnectPeer() {
        discoveryManager.disconnect()
        _pairedTarget.value = null
    }

    fun startReceiveMode() {
        transferEngine.startServer(TcpProtocol.DEFAULT_PORT)
        TransferForegroundService.start(getApplication())
        if (discoveryManager.hasRequiredPermissions()) {
            discoveryManager.createGroupForReceiving()
        }
        refreshQrPairingPayload()
    }

    fun stopReceiveMode() {
        transferEngine.stopServer()
        TransferForegroundService.stop(getApplication())
        _activeQrPayload.value = null
    }

    fun refreshQrPairingPayload() {
        transferEngine.startServer(TcpProtocol.DEFAULT_PORT)
        discoveryManager.refreshLocalIp()
        val token = securityManager.rotateActiveSessionToken()
        val ip = connectionStatus.value.localIpAddress
            ?: WifiDirectDiscoveryManager.resolveLocalIpv4Address()
            ?: connectionStatus.value.groupOwnerAddress
            ?: "192.168.49.1"

        val payload = QrPairingPayload(
            deviceName = settings.value.deviceName,
            deviceId = securityManager.getLocalDeviceId(),
            hostIp = ip,
            port = transferEngine.listeningPort.value,
            sessionToken = token,
            wifiDirectMac = discoveryManager.localP2pMac.value,
            expiresAtEpochMs = System.currentTimeMillis() + 10 * 60 * 1000L
        )
        _activeQrPayload.value = payload
    }

    fun encodeQrString(payload: QrPairingPayload): String =
        securityManager.encodeQrPayload(payload)

    fun handleScannedQr(rawText: String): Boolean {
        val payload = securityManager.decodeQrPayload(rawText) ?: run {
            _uiMessages.tryEmit("Invalid Aurevia QR pairing code")
            return false
        }
        if (securityManager.isQrPayloadExpired(payload)) {
            _uiMessages.tryEmit("QR pairing token has expired — generate a fresh code on the receiver")
            return false
        }
        _pairedTarget.value = PairedTarget(
            deviceName = payload.deviceName,
            deviceId = payload.deviceId,
            hostIp = payload.hostIp,
            port = payload.port,
            sessionToken = payload.sessionToken
        )
        _uiMessages.tryEmit("Paired securely with ${payload.deviceName} (${payload.hostIp}:${payload.port})")
        return true
    }

    fun setManualTarget(hostIp: String, port: Int = TcpProtocol.DEFAULT_PORT, peerName: String = "Direct Peer") {
        val cleaned = hostIp.trim()
        if (cleaned.isBlank()) return
        _pairedTarget.value = PairedTarget(
            deviceName = peerName,
            deviceId = "",
            hostIp = cleaned,
            port = port,
            sessionToken = ""
        )
        _uiMessages.tryEmit("Target set to $cleaned:$port")
    }

    fun showMessage(message: String) {
        _uiMessages.tryEmit(message)
    }

    fun addFilesFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(vmExceptionHandler) {
            val resolved = runCatching { storageRepository.resolveFilesFromUris(uris) }
                .onFailure { _uiMessages.tryEmit("Unable to access one or more selected files") }
                .getOrDefault(emptyList())
            if (resolved.isNotEmpty()) {
                _selectedFiles.update { existing ->
                    val existingUris = existing.map { it.uri }.toSet()
                    existing + resolved.filterNot { it.uri in existingUris }
                }
                _uiMessages.tryEmit("Added ${resolved.size} file(s) to send queue")
            }
        }
    }

    fun addFolderFromTreeUri(treeUri: Uri) {
        viewModelScope.launch(vmExceptionHandler) {
            val resolved = runCatching { storageRepository.resolveFilesFromTreeUri(treeUri) }
                .onFailure { _uiMessages.tryEmit("Unable to read selected folder") }
                .getOrDefault(emptyList())
            _selectedFiles.update { existing ->
                val existingUris = existing.map { it.uri }.toSet()
                existing + resolved.filterNot { it.uri in existingUris }
            }
            _uiMessages.tryEmit("Added ${resolved.size} file(s) from selected folder")
        }
    }

    fun removeSelectedFile(id: String) {
        _selectedFiles.update { list -> list.filterNot { it.id == id } }
    }

    fun clearSelectedFiles() {
        _selectedFiles.value = emptyList()
    }

    fun setCategoryFilter(category: FileCategory?) {
        _selectedCategoryFilter.value = category
    }

    fun startSendingSelectedFiles(): Boolean {
        val files = _selectedFiles.value
        if (files.isEmpty()) {
            _uiMessages.tryEmit("Select at least one file to send")
            return false
        }
        val target = _pairedTarget.value
        val fallbackIp = connectionStatus.value.groupOwnerAddress
        val hostIp = target?.hostIp?.takeIf { it.isNotBlank() } ?: fallbackIp
        if (hostIp.isNullOrBlank()) {
            _uiMessages.tryEmit("Connect to a nearby device or scan a receiver QR code first")
            return false
        }
        val peerName = target?.deviceName
            ?: connectionStatus.value.connectedPeerName
            ?: hostIp
        val port = target?.port ?: TcpProtocol.DEFAULT_PORT
        val token = target?.sessionToken ?: ""

        TransferForegroundService.start(getApplication())
        transferEngine.sendFiles(
            files = files,
            targetHost = hostIp,
            targetPort = port,
            peerName = peerName,
            sessionToken = token
        )
        _selectedFiles.value = emptyList()
        _uiMessages.tryEmit("Transfer initiated to $peerName")
        return true
    }

    fun respondToIncomingRequest(sessionId: String, accept: Boolean, trustDevice: Boolean) {
        transferEngine.respondToIncomingRequest(sessionId, accept, trustDevice)
    }

    fun pauseTransfer(transferId: String) = transferEngine.pauseTransfer(transferId)
    fun retryTransfer(transferId: String) {
        TransferForegroundService.start(getApplication())
        transferEngine.retryTransfer(transferId)
    }
    fun cancelTransfer(transferId: String) = transferEngine.cancelTransfer(transferId)
    fun clearFinishedTransfers() = transferEngine.clearFinishedTransfers()

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch(vmExceptionHandler) { historyRepository.deleteRecord(id) }
    }

    fun clearHistory() {
        viewModelScope.launch(vmExceptionHandler) { historyRepository.clearHistory() }
    }

    fun updateDeviceName(name: String) {
        viewModelScope.launch(vmExceptionHandler) { settingsRepository.updateDeviceName(name) }
    }

    fun updateDownloadDestination(treeUri: Uri?) {
        viewModelScope.launch(vmExceptionHandler) {
            runCatching {
                if (treeUri == null) {
                    settingsRepository.updateDownloadDestination(null, "App Private Vault (Internal)")
                } else {
                    storageRepository.persistTreePermission(treeUri)
                    val label = storageRepository.getFolderDisplayName(treeUri)
                    settingsRepository.updateDownloadDestination(treeUri.toString(), label)
                }
            }.onFailure {
                _uiMessages.tryEmit("Could not update download folder")
            }
        }
    }

    fun updateAppearanceMode(mode: AppearanceMode) {
        viewModelScope.launch(vmExceptionHandler) { settingsRepository.updateAppearanceMode(mode) }
    }

    fun updateAutoAcceptTrusted(enabled: Boolean) {
        viewModelScope.launch(vmExceptionHandler) { settingsRepository.updateAutoAcceptTrusted(enabled) }
    }

    fun updateTransferNotifications(enabled: Boolean) {
        viewModelScope.launch(vmExceptionHandler) { settingsRepository.updateTransferNotifications(enabled) }
    }

    fun updateMaxConcurrency(limit: Int) {
        viewModelScope.launch(vmExceptionHandler) { settingsRepository.updateMaxConcurrency(limit) }
    }

    fun removeTrustedDevice(deviceId: String) {
        viewModelScope.launch(vmExceptionHandler) { settingsRepository.removeTrustedDevice(deviceId) }
    }

    override fun onCleared() {
        discoveryManager.unregister()
        super.onCleared()
    }
}
