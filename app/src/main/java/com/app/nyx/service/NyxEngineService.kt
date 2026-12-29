package com.app.nyx.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.app.nyx.MainActivity
import com.app.nyx.R
import com.app.nyx.data.NyxAutoVault
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.NyxPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Foreground service that supervises the embedded Go whatsmeow binary (libnyx_engine.so):
 * - Runs NyxAutoVault.autoRestoreIfNeeded BEFORE booting engine on fresh install/reset.
 * - Continuously backs up new messages & media to /Documents/NYX/ in background (every 6s).
 * - Provides a direct "Nonaktifkan" action button in the notification shade to turn off Nyx Shield.
 */
class NyxEngineService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var engineProcess: Process? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var reconnectDebounceJob: Job? = null
    private var reconnectClient: NyxEngineClient? = null
    private var serviceStartedAtMs: Long = 0L
    @Volatile
    private var hadNetworkLoss: Boolean = false
    @Volatile
    private var lastNetworkHandle: Long = -1L
    @Volatile
    private var lastDnsSignature: String = ""

    override fun onCreate() {
        super.onCreate()
        serviceStartedAtMs = System.currentTimeMillis()
        createNotificationChannel()
        val notif = buildNotification("Nyx Shield aktif di latar belakang")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        registerNetworkWatcher()
        startSupervisorLoop()
        startAutoBackupLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISABLE_SHIELD -> {
                NyxPreferences(applicationContext).shieldEnabled = false
                if (NyxHdStatusUploader.isPosting) {
                    NyxHdStatusUploader.cancelUpload(applicationContext)
                }
                serviceScope.launch {
                    runCatching { NyxAutoVault.autoSyncToExternal(applicationContext) }
                    stopEngineProcess()
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_CANCEL_HD_STATUS -> {
                NyxHdStatusUploader.cancelUpload(applicationContext)
                return START_STICKY
            }
            ACTION_STOP -> {
                if (NyxHdStatusUploader.isPosting) {
                    NyxHdStatusUploader.cancelUpload(applicationContext)
                }
                stopEngineProcess()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterNetworkWatcher()
        stopEngineProcess()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun registerNetworkWatcher() {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val initialNet = cm.activeNetwork
            if (initialNet == null) {
                hadNetworkLoss = true
            } else {
                lastNetworkHandle = initialNet.networkHandle
                lastDnsSignature = resolveActiveDnsServers()
            }
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: Network) {
                    hadNetworkLoss = true
                }

                override fun onAvailable(network: Network) {
                    val caps = cm.getNetworkCapabilities(network)
                    if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        val handle = network.networkHandle
                        val switched = lastNetworkHandle != -1L && lastNetworkHandle != handle
                        val recoveredFromOffline = hadNetworkLoss
                        lastNetworkHandle = handle
                        hadNetworkLoss = false
                        if (recoveredFromOffline || switched) {
                            scheduleEngineReconnect(force = true)
                        }
                    }
                }

                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                    val caps = cm.getNetworkCapabilities(network)
                    if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        val freshDns = linkProperties.dnsServers
                            .mapNotNull { it.hostAddress }
                            .filter { it.isNotBlank() && !it.startsWith("127.") && it != "::1" }
                            .joinToString(",")
                        if (freshDns.isNotBlank() && freshDns != lastDnsSignature) {
                            lastDnsSignature = freshDns
                            // Never kill a healthy live socket on routine IPv6/DHCP link updates
                            scheduleEngineReconnect(force = false)
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun unregisterNetworkWatcher() {
        runCatching {
            val cb = networkCallback ?: return
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
            networkCallback = null
        }
    }

    private fun scheduleEngineReconnect(force: Boolean) {
        if (!force && System.currentTimeMillis() - serviceStartedAtMs < 2_500L) return
        reconnectDebounceJob?.cancel()
        reconnectDebounceJob = serviceScope.launch {
            delay(1_200L)
            val token = NyxPreferences(applicationContext).getOrCreateEngineToken()
            val client = reconnectClient ?: NyxEngineClient(token).also { reconnectClient = it }
            val dnsArg = resolveActiveDnsServers()
            runCatching {
                client.reconnect(dnsArg, force = force)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun resolveActiveDnsServers(): String {
        return runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork ?: return@runCatching ""
            val props = cm.getLinkProperties(network) ?: return@runCatching ""
            props.dnsServers
                .mapNotNull { it.hostAddress }
                .filter { it.isNotBlank() && !it.startsWith("127.") && it != "::1" }
                .joinToString(",")
        }.getOrDefault("")
    }

    private fun startAutoBackupLoop() {
        serviceScope.launch {
            delay(20_000L)
            while (isActive) {
                runCatching {
                    NyxAutoVault.autoSyncToExternal(applicationContext, pruneDeletedMedia = false)
                }
                delay(90_000L)
            }
        }
    }

    private fun startSupervisorLoop() {
        serviceScope.launch {
            // Auto-restore from /Documents/NYX/ BEFORE Go engine boots on fresh install/reset
            runCatching { NyxAutoVault.autoRestoreIfNeeded(applicationContext) }

            val prefs = NyxPreferences(applicationContext)
            val token = prefs.getOrCreateEngineToken()
            val dataDir = File(filesDir, "nyx_engine").apply { mkdirs() }
            val binary = File(applicationInfo.nativeLibraryDir, "libnyx_engine.so")

            while (isActive) {
                if (!binary.exists()) {
                    updateNotification("Engine binary belum tersedia di build ini")
                    delay(10_000L)
                    continue
                }

                try {
                    val dnsArg = resolveActiveDnsServers()
                    val pb = ProcessBuilder(
                        binary.absolutePath,
                        "-port", NyxEngineClient.ENGINE_PORT.toString(),
                        "-data", dataDir.absolutePath,
                        "-token", token,
                        "-dns", dnsArg
                    ).apply {
                        directory(dataDir)
                        redirectErrorStream(true)
                        environment()["SSL_CERT_DIR"] =
                            "/apex/com.android.conscrypt/cacerts:/system/etc/security/cacerts"
                    }
                    val proc = pb.start()
                    engineProcess = proc
                    updateNotification("Nyx Shield aktif • Auto-Decrypt Sekali Lihat & Anti-Hapus")

                    proc.inputStream.bufferedReader().use { reader ->
                        while (reader.readLine() != null) {
                            // Keep stream drained
                        }
                    }
                    proc.waitFor()
                } catch (_: Exception) {
                    // Wait and restart gracefully
                } finally {
                    engineProcess = null
                }

                delay(2_500L)
            }
        }
    }

    private fun stopEngineProcess() {
        runCatching {
            engineProcess?.destroy()
            engineProcess = null
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nyx Shield Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menjaga koneksi WhatsApp Nyx tetap aktif untuk Sekali Lihat & Anti-Hapus"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(subtitle: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disableIntent = Intent(this, NyxEngineService::class.java).apply {
            action = ACTION_DISABLE_SHIELD
        }
        val disablePi = PendingIntent.getService(
            this,
            1,
            disableIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nyx_notif)
            .setContentTitle("Nyx Shield")
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .addAction(0, "Nonaktifkan", disablePi)
            .build()
    }

    private fun updateNotification(subtitle: String) {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, buildNotification(subtitle))
        }
    }

    companion object {
        private const val CHANNEL_ID = "nyx_engine_channel"
        private const val NOTIF_ID = 7071
        const val ACTION_STOP = "com.app.nyx.ACTION_STOP_ENGINE"
        const val ACTION_CANCEL_HD_STATUS = "com.app.nyx.ACTION_CANCEL_HD_STATUS"
        const val ACTION_DISABLE_SHIELD = "com.app.nyx.ACTION_DISABLE_SHIELD"

        fun start(context: Context) {
            val intent = Intent(context, NyxEngineService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, NyxEngineService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}