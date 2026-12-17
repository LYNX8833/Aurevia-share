package com.example.domain.model

import android.net.Uri

enum class FileCategory(val label: String) {
    IMAGE("Images"),
    VIDEO("Videos"),
    AUDIO("Audio"),
    DOCUMENT("Documents"),
    APK("APKs"),
    OTHER("Other")
}

data class FileSelectionItem(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val category: FileCategory,
    val sha256: String? = null
)

enum class PeerAvailability(val label: String) {
    AVAILABLE("Available"),
    INVITED("Invited"),
    CONNECTED("Connected"),
    FAILED("Failed"),
    UNAVAILABLE("Unavailable")
}

data class PeerDevice(
    val deviceName: String,
    val deviceAddress: String,
    val availability: PeerAvailability,
    val primaryDeviceType: String = "",
    val isGroupOwner: Boolean = false
)

enum class ConnectionState {
    IDLE,
    DISCOVERING,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class ConnectionStatusInfo(
    val state: ConnectionState = ConnectionState.IDLE,
    val wifiP2pEnabled: Boolean = false,
    val connectedPeerName: String? = null,
    val connectedPeerAddress: String? = null,
    val groupOwnerAddress: String? = null,
    val isGroupOwner: Boolean = false,
    val localIpAddress: String? = null,
    val statusDetail: String = "Ready for peer discovery"
)

enum class TransferDirection {
    SEND,
    RECEIVE
}

enum class TransferStatus {
    QUEUED,
    AWAITING_APPROVAL,
    IN_PROGRESS,
    PAUSED,
    VERIFYING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class ActiveTransferItem(
    val transferId: String,
    val sessionId: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val bytesTransferred: Long = 0L,
    val speedBytesPerSec: Double = 0.0,
    val etaSeconds: Long = -1L,
    val status: TransferStatus = TransferStatus.QUEUED,
    val direction: TransferDirection,
    val peerName: String,
    val expectedSha256: String = "",
    val verifiedSha256: String = "",
    val errorMessage: String? = null,
    val localFilePath: String? = null,
    val sourceUri: Uri? = null,
    val hostAddress: String = "",
    val hostPort: Int = 48820,
    val sessionToken: String = ""
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val speedMbPerSec: Double
        get() = speedBytesPerSec / (1024.0 * 1024.0)
}

data class IncomingFileManifest(
    val transferId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String
)

data class IncomingTransferRequest(
    val sessionId: String,
    val senderName: String,
    val senderDeviceId: String,
    val sessionToken: String,
    val tokenVerified: Boolean,
    val isTrustedPeer: Boolean,
    val totalBytes: Long,
    val files: List<IncomingFileManifest>,
    val remoteAddress: String
)

data class QrPairingPayload(
    val protocol: String = "AUREVIA_QR_V1",
    val deviceName: String,
    val deviceId: String,
    val hostIp: String,
    val port: Int,
    val sessionToken: String,
    val wifiDirectMac: String? = null,
    val expiresAtEpochMs: Long
)

enum class AppearanceMode(val label: String) {
    DARK("Dark Navy"),
    LIGHT("Light Slate"),
    SYSTEM("System Default")
}

data class AppSettings(
    val deviceName: String,
    val downloadTreeUri: String? = null,
    val downloadFolderLabel: String = "App Private Vault (Internal)",
    val appearanceMode: AppearanceMode = AppearanceMode.DARK,
    val autoAcceptTrustedDevices: Boolean = false,
    val transferNotificationsEnabled: Boolean = true,
    val maxConcurrentTransfers: Int = 2,
    val trustedDeviceIds: Set<String> = emptySet()
)
