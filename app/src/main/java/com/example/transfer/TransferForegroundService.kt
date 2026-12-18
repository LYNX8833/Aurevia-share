package com.example.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.AureviaApp
import com.example.MainActivity
import com.example.R
import com.example.domain.model.TransferStatus
import com.example.presentation.Formatters
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class TransferForegroundService : Service() {

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private var monitorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotification = buildTransferNotification(
            title = "Aurevia Share Engine Ready",
            text = "Listening for encrypted peer-to-peer transfers",
            progress = -1,
            ongoing = true
        )

        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, initialNotification)
            }
        }.isSuccess

        if (!started || intent?.action == ACTION_STOP) {
            releaseLocks()
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        observeTransfers()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        releaseLocks()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf(startId)
    }

    private fun observeTransfers() {
        if (monitorJob?.isActive == true) return
        val container = (application as? AureviaApp)?.container ?: run {
            stopSelf()
            return
        }
        val notifManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

        var serverSeenRunning = false
        monitorJob = serviceScope.launch {
            combine(
                container.transferEngine.activeTransfers,
                container.transferEngine.isServerRunning,
                container.settingsRepository.settings
            ) { transfers, serverRunning, settings ->
                Triple(transfers, serverRunning, settings)
            }.catch {
                releaseLocks()
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                stopSelf()
            }.collectLatest { (transfers, serverRunning, settings) ->
                if (serverRunning) serverSeenRunning = true

                val active = transfers.filter {
                    it.status == TransferStatus.IN_PROGRESS ||
                        it.status == TransferStatus.QUEUED ||
                        it.status == TransferStatus.AWAITING_APPROVAL ||
                        it.status == TransferStatus.VERIFYING
                }

                if (active.isNotEmpty()) {
                    acquireLocks()
                    val totalBytes = active.sumOf { it.totalBytes }.coerceAtLeast(1L)
                    val transferredBytes = active.sumOf { it.bytesTransferred }
                    val pct = ((transferredBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    val speedMb = active
                        .filter { it.status == TransferStatus.IN_PROGRESS }
                        .sumOf { it.speedMbPerSec }
                    val batchEtaSec = Formatters.computeBatchEtaSeconds(active)
                    val title = if (active.size == 1) {
                        active.first().fileName
                    } else {
                        "Transferring ${active.size} files"
                    }
                    val etaSegment = if (batchEtaSec >= 0L) " • ETA ${Formatters.formatEta(batchEtaSec)}" else ""
                    val detail = "${Formatters.formatBytes(transferredBytes)} / ${Formatters.formatBytes(totalBytes)} • ${Formatters.formatSpeed(speedMb)}$etaSegment"
                    if (settings.transferNotificationsEnabled && canPostNotifications()) {
                        runCatching {
                            notifManager?.notify(
                                NOTIFICATION_ID,
                                buildTransferNotification(title, detail, pct, ongoing = true)
                            )
                        }
                    }
                } else {
                    releaseLocks()
                    if (!serverRunning) {
                        if (!serverSeenRunning) {
                            kotlinx.coroutines.delay(1_500L)
                            if (container.transferEngine.isServerRunning.value ||
                                container.transferEngine.activeTransfers.value.any {
                                    it.status == TransferStatus.IN_PROGRESS ||
                                        it.status == TransferStatus.QUEUED ||
                                        it.status == TransferStatus.AWAITING_APPROVAL ||
                                        it.status == TransferStatus.VERIFYING
                                }
                            ) {
                                return@collectLatest
                            }
                        }
                        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                        stopSelf()
                    } else if (settings.transferNotificationsEnabled && canPostNotifications()) {
                        val lastFinished = transfers.firstOrNull {
                            it.status == TransferStatus.COMPLETED || it.status == TransferStatus.FAILED
                        }
                        val detail = when (lastFinished?.status) {
                            TransferStatus.COMPLETED -> "Last verified: ${lastFinished.fileName}"
                            TransferStatus.FAILED -> "Attention needed: ${lastFinished.fileName}"
                            else -> "Ready for incoming P2P transfers on port ${container.transferEngine.listeningPort.value}"
                        }
                        runCatching {
                            notifManager?.notify(
                                NOTIFICATION_ID,
                                buildTransferNotification("Aurevia Receive Ready", detail, -1, ongoing = true)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun buildTransferNotification(
        title: String,
        text: String,
        progress: Int,
        ongoing: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_TRANSFERS)
            .setSmallIcon(R.drawable.ic_stat_aurevia)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .apply {
                if (progress in 0..100) {
                    setProgress(100, progress, false)
                }
            }
            .build()
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AureviaShare::TransferWakeLock")?.apply {
                    setReferenceCounted(false)
                    acquire(30 * 60 * 1000L)
                }
            }
        }
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "AureviaShare::TransferWifiLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    override fun onDestroy() {
        releaseLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_TRANSFERS = "aurevia_transfers"
        const val CHANNEL_REQUESTS = "aurevia_requests"
        const val NOTIFICATION_ID = 4801
        const val ACTION_STOP = "com.example.transfer.ACTION_STOP"

        fun ensureNotificationChannels(context: Context) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val transfers = NotificationChannel(
                    CHANNEL_TRANSFERS,
                    context.getString(R.string.notif_channel_transfers),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notif_channel_transfers_desc)
                }
                val requests = NotificationChannel(
                    CHANNEL_REQUESTS,
                    context.getString(R.string.notif_channel_requests),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notif_channel_requests_desc)
                }
                nm.createNotificationChannel(transfers)
                nm.createNotificationChannel(requests)
            }
        }

        fun start(context: Context) {
            runCatching {
                val appCtx = context.applicationContext
                val intent = Intent(appCtx, TransferForegroundService::class.java)
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val appCtx = context.applicationContext
                appCtx.stopService(Intent(appCtx, TransferForegroundService::class.java))
            }
        }
    }
}
