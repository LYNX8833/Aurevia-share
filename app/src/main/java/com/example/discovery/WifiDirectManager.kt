package com.example.discovery

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkInfo
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.domain.model.ConnectionState
import com.example.domain.model.ConnectionStatusInfo
import com.example.domain.model.PeerAvailability
import com.example.domain.model.PeerDevice
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.Inet4Address
import java.net.NetworkInterface

interface PeerDiscoveryManager {
    val peers: StateFlow<List<PeerDevice>>
    val connectionStatus: StateFlow<ConnectionStatusInfo>
    val events: SharedFlow<String>
    val localP2pMac: StateFlow<String?>

    fun register()
    fun unregister()
    fun hasRequiredPermissions(): Boolean
    fun startDiscovery()
    fun stopDiscovery()
    fun connectToPeer(deviceAddress: String)
    fun createGroupForReceiving()
    fun disconnect()
    fun refreshLocalIp()
}

class WifiDirectDiscoveryManager(
    context: Context
) : PeerDiscoveryManager {

    private val appContext: Context = context.applicationContext

    private val wifiP2pManager: WifiP2pManager? = runCatching {
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    }.getOrNull()

    private var channel: WifiP2pManager.Channel? = null
    @Volatile
    private var isRegistered = false

    private val _peers = MutableStateFlow<List<PeerDevice>>(emptyList())
    override val peers: StateFlow<List<PeerDevice>> = _peers.asStateFlow()

    private val _connectionStatus = MutableStateFlow(
        ConnectionStatusInfo(localIpAddress = resolveLocalIpv4Address())
    )
    override val connectionStatus: StateFlow<ConnectionStatusInfo> = _connectionStatus.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val events: SharedFlow<String> = _events.asSharedFlow()

    private val _localP2pMac = MutableStateFlow<String?>(null)
    override val localP2pMac: StateFlow<String?> = _localP2pMac.asStateFlow()

    private val intentFilter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
    }

    private val peerListListener = WifiP2pManager.PeerListListener { peerList ->
        val rawDevices = peerList?.deviceList.orEmpty()
        val mapped = rawDevices.mapNotNull { device ->
            if (device == null) return@mapNotNull null
            val safeName = device.deviceName?.takeIf { it.isNotBlank() } ?: "Android Device"
            val safeAddress = device.deviceAddress?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PeerDevice(
                deviceName = safeName,
                deviceAddress = safeAddress,
                availability = mapStatus(device.status),
                primaryDeviceType = device.primaryDeviceType.orEmpty(),
                isGroupOwner = device.isGroupOwner
            )
        }.sortedBy { it.deviceName.lowercase() }
        _peers.value = mapped

        val connectedPeer = mapped.firstOrNull { it.availability == PeerAvailability.CONNECTED }
        if (connectedPeer != null) {
            _connectionStatus.update {
                it.copy(
                    connectedPeerName = connectedPeer.deviceName,
                    connectedPeerAddress = connectedPeer.deviceAddress
                )
            }
        }
    }

    private val connectionInfoListener = WifiP2pManager.ConnectionInfoListener { info: WifiP2pInfo? ->
        if (info == null) return@ConnectionInfoListener
        val goIp = info.groupOwnerAddress?.hostAddress
        val localIp = resolveLocalIpv4Address() ?: if (info.isGroupOwner) goIp else null
        if (info.groupFormed) {
            _connectionStatus.update { current ->
                current.copy(
                    state = ConnectionState.CONNECTED,
                    groupOwnerAddress = goIp,
                    isGroupOwner = info.isGroupOwner,
                    localIpAddress = localIp,
                    statusDetail = if (info.isGroupOwner) {
                        "Wi-Fi Direct Group Owner active (${goIp ?: "192.168.49.1"})"
                    } else {
                        "Connected to Group Owner (${goIp ?: "unknown"})"
                    }
                )
            }
            _events.tryEmit("Wi-Fi Direct link established (${if (info.isGroupOwner) "Host" else "Client"})")
        } else {
            _connectionStatus.update { current ->
                current.copy(
                    state = if (current.state == ConnectionState.DISCOVERING) ConnectionState.DISCOVERING else ConnectionState.IDLE,
                    groupOwnerAddress = null,
                    isGroupOwner = false,
                    connectedPeerName = null,
                    connectedPeerAddress = null,
                    localIpAddress = resolveLocalIpv4Address(),
                    statusDetail = "Ready for peer discovery"
                )
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED
                    )
                    val enabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    _connectionStatus.update {
                        it.copy(
                            wifiP2pEnabled = enabled,
                            statusDetail = if (enabled) it.statusDetail else "Enable Wi-Fi to discover nearby devices"
                        )
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    if (hasRequiredPermissions()) {
                        channel?.let { ch ->
                            runCatching { wifiP2pManager?.requestPeers(ch, peerListListener) }
                        }
                    }
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val isConnected = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val p2pInfo = intent.getParcelableExtra(
                                WifiP2pManager.EXTRA_WIFI_P2P_INFO,
                                WifiP2pInfo::class.java
                            )
                            p2pInfo?.groupFormed == true
                        } else {
                            @Suppress("DEPRECATION")
                            val netInfo = intent.getParcelableExtra<NetworkInfo>(WifiP2pManager.EXTRA_NETWORK_INFO)
                            netInfo?.isConnected == true
                        }
                    }.getOrDefault(false)

                    if (isConnected && hasRequiredPermissions()) {
                        channel?.let { ch ->
                            runCatching { wifiP2pManager?.requestConnectionInfo(ch, connectionInfoListener) }
                            runCatching { wifiP2pManager?.requestPeers(ch, peerListListener) }
                        }
                    } else if (!isConnected) {
                        _connectionStatus.update {
                            it.copy(
                                state = ConnectionState.IDLE,
                                groupOwnerAddress = null,
                                isGroupOwner = false,
                                connectedPeerName = null,
                                connectedPeerAddress = null,
                                localIpAddress = resolveLocalIpv4Address(),
                                statusDetail = "Disconnected"
                            )
                        }
                    }
                }

                WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                    val device = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(
                                WifiP2pManager.EXTRA_WIFI_P2P_DEVICE,
                                WifiP2pDevice::class.java
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)
                        }
                    }.getOrNull()
                    device?.deviceAddress?.takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" }?.let {
                        _localP2pMac.value = it
                    }
                }
            }
        }
    }

    override fun register() {
        if (isRegistered) return
        val mgr = wifiP2pManager
        if (mgr == null) {
            _connectionStatus.update {
                it.copy(
                    wifiP2pEnabled = false,
                    statusDetail = "Wi-Fi Direct hardware unavailable on this device"
                )
            }
            return
        }
        channel = runCatching {
            mgr.initialize(appContext, Looper.getMainLooper()) {
                if (isRegistered) {
                    channel = runCatching {
                        mgr.initialize(appContext, Looper.getMainLooper(), null)
                    }.getOrNull()
                }
            }
        }.getOrNull()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, intentFilter, Context.RECEIVER_EXPORTED)
            } else {
                appContext.registerReceiver(receiver, intentFilter)
            }
            isRegistered = true
        }.onFailure {
            _events.tryEmit("Unable to register Wi-Fi Direct receiver")
        }
        refreshLocalIp()
    }

    override fun unregister() {
        if (!isRegistered) return
        isRegistered = false
        runCatching { appContext.unregisterReceiver(receiver) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching { channel?.close() }
        }
        channel = null
    }

    override fun hasRequiredPermissions(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.NEARBY_WIFI_DEVICES
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    override fun startDiscovery() {
        val mgr = wifiP2pManager ?: run {
            _events.tryEmit("Wi-Fi Direct is not supported on this device")
            return
        }
        val ch = channel ?: run {
            register()
            channel
        } ?: return

        if (!hasRequiredPermissions()) {
            _events.tryEmit("Nearby Wi-Fi permission is required for discovery")
            return
        }

        _connectionStatus.update {
            it.copy(state = ConnectionState.DISCOVERING, statusDetail = "Scanning nearby Wi-Fi Direct devices...")
        }

        runCatching {
            mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _events.tryEmit("Peer discovery started")
                }

                override fun onFailure(reason: Int) {
                    val msg = reasonMessage(reason)
                    _connectionStatus.update {
                        it.copy(state = ConnectionState.ERROR, statusDetail = "Discovery failed: $msg")
                    }
                    _events.tryEmit("Discovery failed: $msg")
                }
            })
        }.onFailure { ex ->
            _connectionStatus.update {
                it.copy(state = ConnectionState.ERROR, statusDetail = ex.message ?: "Discovery unavailable")
            }
            _events.tryEmit("Unable to start Wi-Fi Direct discovery")
        }
    }

    @SuppressLint("MissingPermission")
    override fun stopDiscovery() {
        val mgr = wifiP2pManager ?: return
        val ch = channel ?: return
        if (!hasRequiredPermissions()) return
        runCatching {
            mgr.stopPeerDiscovery(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _connectionStatus.update {
                        if (it.state == ConnectionState.DISCOVERING) {
                            it.copy(state = ConnectionState.IDLE, statusDetail = "Discovery paused")
                        } else it
                    }
                }

                override fun onFailure(reason: Int) = Unit
            })
        }
    }

    @SuppressLint("MissingPermission")
    override fun connectToPeer(deviceAddress: String) {
        if (deviceAddress.isBlank()) return
        val mgr = wifiP2pManager ?: return
        val ch = channel ?: return
        if (!hasRequiredPermissions()) {
            _events.tryEmit("Permission required to connect")
            return
        }

        val peerName = _peers.value.firstOrNull { it.deviceAddress == deviceAddress }?.deviceName ?: deviceAddress
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
            groupOwnerIntent = 0
        }

        _connectionStatus.update {
            it.copy(
                state = ConnectionState.CONNECTING,
                connectedPeerName = peerName,
                connectedPeerAddress = deviceAddress,
                statusDetail = "Connecting to $peerName..."
            )
        }

        runCatching {
            mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _events.tryEmit("Connection invitation sent to $peerName")
                }

                override fun onFailure(reason: Int) {
                    val msg = reasonMessage(reason)
                    _connectionStatus.update {
                        it.copy(state = ConnectionState.ERROR, statusDetail = "Connection failed: $msg")
                    }
                    _events.tryEmit("Connection to $peerName failed: $msg")
                }
            })
        }.onFailure { ex ->
            _connectionStatus.update {
                it.copy(state = ConnectionState.ERROR, statusDetail = ex.message ?: "Connection failed")
            }
            _events.tryEmit("Unable to initiate connection to $peerName")
        }
    }

    @SuppressLint("MissingPermission")
    override fun createGroupForReceiving() {
        val mgr = wifiP2pManager ?: return
        val ch = channel ?: return
        if (!hasRequiredPermissions()) {
            _events.tryEmit("Permission required to create Wi-Fi Direct group")
            return
        }
        runCatching {
            mgr.createGroup(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _events.tryEmit("Wi-Fi Direct receiving group created")
                    if (hasRequiredPermissions()) {
                        runCatching { mgr.requestConnectionInfo(ch, connectionInfoListener) }
                    }
                }

                override fun onFailure(reason: Int) {
                    _events.tryEmit("Group create info: ${reasonMessage(reason)}")
                }
            })
        }
    }

    @SuppressLint("MissingPermission")
    override fun disconnect() {
        val mgr = wifiP2pManager ?: return
        val ch = channel ?: return
        runCatching { mgr.cancelConnect(ch, null) }
        runCatching {
            mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _connectionStatus.update {
                        it.copy(
                            state = ConnectionState.IDLE,
                            groupOwnerAddress = null,
                            isGroupOwner = false,
                            connectedPeerName = null,
                            connectedPeerAddress = null,
                            localIpAddress = resolveLocalIpv4Address(),
                            statusDetail = "Disconnected"
                        )
                    }
                    _events.tryEmit("Disconnected from Wi-Fi Direct group")
                }

                override fun onFailure(reason: Int) {
                    _connectionStatus.update {
                        it.copy(
                            state = ConnectionState.IDLE,
                            groupOwnerAddress = null,
                            isGroupOwner = false,
                            connectedPeerName = null,
                            connectedPeerAddress = null,
                            statusDetail = "Disconnected"
                        )
                    }
                }
            })
        }
    }

    override fun refreshLocalIp() {
        val ip = resolveLocalIpv4Address()
        _connectionStatus.update { it.copy(localIpAddress = ip) }
    }

    private fun mapStatus(status: Int): PeerAvailability {
        return when (status) {
            WifiP2pDevice.AVAILABLE -> PeerAvailability.AVAILABLE
            WifiP2pDevice.INVITED -> PeerAvailability.INVITED
            WifiP2pDevice.CONNECTED -> PeerAvailability.CONNECTED
            WifiP2pDevice.FAILED -> PeerAvailability.FAILED
            else -> PeerAvailability.UNAVAILABLE
        }
    }

    private fun reasonMessage(reason: Int): String {
        return when (reason) {
            WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct unsupported"
            WifiP2pManager.ERROR -> "Internal Wi-Fi P2P error"
            WifiP2pManager.BUSY -> "Wi-Fi subsystem busy"
            WifiP2pManager.NO_SERVICE_REQUESTS -> "No service requests"
            else -> "Error code $reason"
        }
    }

    companion object {
        fun resolveLocalIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<Pair<Int, String>>()
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.orEmpty().lowercase()
                    val addrs = iface.inetAddresses?.toList().orEmpty()
                    for (addr in addrs) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val ip = addr.hostAddress ?: continue
                            val priority = when {
                                name.startsWith("p2p") -> 1
                                name.startsWith("wlan") -> 2
                                else -> 3
                            }
                            candidates.add(priority to ip)
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second
            }.getOrNull()
        }
    }
}
