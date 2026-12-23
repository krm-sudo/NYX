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
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.app.nyx.MainActivity
import com.app.nyx.R
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.NyxPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Foreground service that supervises the embedded Go whatsmeow binary (libnyx_engine.so)
 * unpacked inside applicationInfo.nativeLibraryDir.
 */
class NyxEngineService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var engineProcess: Process? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notif = buildNotification("NYX Shield aktif di latar belakang")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        startSupervisorLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEngineProcess()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopEngineProcess()
        serviceScope.cancel()
        super.onDestroy()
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

    private fun startSupervisorLoop() {
        serviceScope.launch {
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
                    updateNotification("NYX Shield aktif • Auto-Decrypt View-Once & Anti-Hapus")

                    // Drain stdout/stderr so pipe never blocks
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
                "NYX Shield Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menjaga koneksi WhatsApp NYX tetap aktif untuk View-Once & Anti-Hapus"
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
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nyx_notif)
            .setContentTitle("NYX Shield")
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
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

        fun start(context: Context) {
            val intent = Intent(context, NyxEngineService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

        fun stop(context: Context) {
            val intent = Intent(context, NyxEngineService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

}