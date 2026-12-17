package com.example

import android.app.Application
import android.content.Context
import com.example.database.AureviaDatabase
import com.example.database.RoomTransferHistoryRepository
import com.example.database.TransferHistoryRepository
import com.example.discovery.PeerDiscoveryManager
import com.example.discovery.WifiDirectDiscoveryManager
import com.example.security.DefaultSecurityManager
import com.example.security.SecurityManager
import com.example.settings.DataStoreSettingsRepository
import com.example.settings.SettingsRepository
import com.example.storage.AndroidStorageRepository
import com.example.storage.StorageRepository
import com.example.transfer.TcpTransferEngine
import com.example.transfer.TransferEngine
import com.example.transfer.TransferForegroundService

class AureviaContainer(context: Context) {
    private val appContext = context.applicationContext

    val securityManager: SecurityManager = DefaultSecurityManager(appContext)
    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(appContext)
    val database: AureviaDatabase = AureviaDatabase.getInstance(appContext)
    val historyRepository: TransferHistoryRepository = RoomTransferHistoryRepository(database.transferHistoryDao())
    val storageRepository: StorageRepository = AndroidStorageRepository(appContext, securityManager)
    val discoveryManager: PeerDiscoveryManager = WifiDirectDiscoveryManager(appContext)
    val transferEngine: TransferEngine = TcpTransferEngine(
        securityManager = securityManager,
        storageRepository = storageRepository,
        historyRepository = historyRepository,
        settingsRepository = settingsRepository
    )
}

class AureviaApp : Application() {
    lateinit var container: AureviaContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AureviaContainer(this)
        TransferForegroundService.ensureNotificationChannels(this)
    }
}
