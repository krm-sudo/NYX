package com.app.nyx.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import com.app.nyx.MainActivity
import com.app.nyx.R
import com.app.nyx.data.NyxEngineClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Background-capable HD Status Uploader (vc79):
 * - Runs in an app-scoped SupervisorJob so leaving HdStatusScreen or backgrounding NYX
 *   does NOT cancel the upload.
 * - Shows a progress notification (with a "Batal" action button) and a final completion
 *   notification ONLY when the user has left NYX (`isAppInForeground == false`).
 * - Auto-dismisses any upload notification immediately when the user returns to NYX.
 */
object NyxHdStatusUploader {

    private const val CHANNEL_PROGRESS = "nyx_hd_status_progress"
    private const val CHANNEL_DONE = "nyx_hd_status_done"
    private const val NOTIF_ID = 7702

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var uploadJob: Job? = null

    @Volatile
    private var pollJob: Job? = null

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var isAppInForeground: Boolean = true

    @Volatile
    private var lastNotifUpdateMs: Long = 0L

    @Volatile
    private var uploadWakeLock: PowerManager.WakeLock? = null

    private fun acquireUploadWakeLock(context: Context) {
        runCatching {
            releaseUploadWakeLock()
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NYX:HdStatusUpload")
            wl.setReferenceCounted(false)
            wl.acquire(4L * 60L * 1000L)
            uploadWakeLock = wl
        }
    }

    private fun releaseUploadWakeLock() {
        runCatching {
            uploadWakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
            uploadWakeLock = null
        }
    }

    var isPosting by mutableStateOf(false)
        private set

    var uploadPercent by mutableIntStateOf(0)
        private set

    var uploadStage by mutableStateOf("Mengirim media ke engine...")
        private set

    var lastError by mutableStateOf<String?>(null)
        private set

    var completedEventId by mutableIntStateOf(0)
        private set

    fun setAppForeground(context: Context, inForeground: Boolean) {
        appContextRef = context.applicationContext
        isAppInForeground = inForeground
        if (inForeground) {
            // User is inside NYX: hide any progress or completion notification immediately
            cancelNotification(context.applicationContext)
        } else {
            // User exited NYX while upload is running: show live progress notification immediately
            if (isPosting) {
                showProgressNotification(context.applicationContext, force = true)
            }
        }
    }

    fun startUpload(
        context: Context,
        client: NyxEngineClient,
        uri: Uri,
        mediaType: String,
        caption: String,
        width: Int,
        height: Int,
        seconds: Int,
        thumbBytes: ByteArray,
        onFinishedUi: (Result<String>) -> Unit = {}
    ) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (isPosting) return

        lastError = null
        uploadPercent = 1
        uploadStage = "Mengirim media ke engine..."
        isPosting = true

        // Poll engine progress in parallel
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isPosting) {
                val prog = runCatching { client.getPostStatusProgress() }.getOrNull()
                if (prog != null) {
                    val (stage, pct) = prog
                    if (stage.isNotBlank()) uploadStage = stage
                    if (pct > uploadPercent) {
                        uploadPercent = pct
                    } else if (pct in 35..79 && uploadPercent < 78) {
                        uploadPercent = (uploadPercent + 1).coerceAtMost(78)
                    } else if (pct in 82..97 && uploadPercent < 96) {
                        uploadPercent = (uploadPercent + 1).coerceAtMost(96)
                    }
                    if (!isAppInForeground && isPosting) {
                        showProgressNotification(appCtx, force = false)
                    }
                }
                delay(380L)
            }
        }

        uploadJob?.cancel()
        acquireUploadWakeLock(appCtx)
        uploadJob = scope.launch {
            val result: Result<String> = try {
                client.postHdStatus(
                    context = appCtx,
                    uri = uri,
                    mediaType = mediaType,
                    caption = caption,
                    width = width,
                    height = height,
                    seconds = seconds,
                    thumbBytes = thumbBytes,
                    onLocalProgress = { pct ->
                        if (pct > uploadPercent) {
                            uploadPercent = pct
                            if (!isAppInForeground && isPosting) {
                                showProgressNotification(appCtx, force = false)
                            }
                        }
                    },
                    onStageChange = { stg ->
                        if (stg.isNotBlank()) {
                            uploadStage = stg
                            if (!isAppInForeground && isPosting) {
                                showProgressNotification(appCtx, force = false)
                            }
                        }
                    }
                )
            } catch (ce: CancellationException) {
                releaseUploadWakeLock()
                cleanupTmpFiles(appCtx)
                isPosting = false
                uploadPercent = 0
                uploadStage = "Mengirim media ke engine..."
                pollJob?.cancel()
                pollJob = null
                cancelNotification(appCtx)
                throw ce
            }

            releaseUploadWakeLock()
            cleanupTmpFiles(appCtx)
            isPosting = false
            pollJob?.cancel()
            pollJob = null

            result.onSuccess {
                uploadPercent = 100
                lastError = null
                completedEventId++
                if (!isAppInForeground) {
                    showDoneNotification(
                        appCtx,
                        title = "Status HD berhasil diunggah",
                        body = "Status kualitas asli sudah tayang di WhatsApp."
                    )
                } else {
                    cancelNotification(appCtx)
                }
            }.onFailure { err ->
                val msg = err.message ?: "Gagal memposting Status HD"
                lastError = msg
                if (!isAppInForeground) {
                    showDoneNotification(
                        appCtx,
                        title = "Gagal mengunggah Status HD",
                        body = msg
                    )
                } else {
                    cancelNotification(appCtx)
                }
            }
            uploadPercent = 0
            uploadStage = "Mengirim media ke engine..."
            onFinishedUi(result)
        }
    }

    fun cancelUpload(context: Context? = null) {
        val ctx = context?.applicationContext ?: appContextRef
        releaseUploadWakeLock()
        uploadJob?.cancel()
        uploadJob = null
        pollJob?.cancel()
        pollJob = null
        isPosting = false
        uploadPercent = 0
        uploadStage = "Mengirim media ke engine..."
        if (ctx != null) {
            cleanupTmpFiles(ctx)
            cancelNotification(ctx)
        }
    }

    fun clearError() {
        lastError = null
    }

    private fun cleanupTmpFiles(context: Context) {
        runCatching {
            File(context.cacheDir, "hd_status_tmp").deleteRecursively()
        }
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val progCh = NotificationChannel(
                CHANNEL_PROGRESS,
                "Progres Unggah Status HD",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menampilkan progres unggah Status HD saat kamu keluar dari Nyx"
                setShowBadge(false)
            }
            val doneCh = NotificationChannel(
                CHANNEL_DONE,
                "Status HD Selesai",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifikasi saat unggah Status HD selesai di latar belakang"
            }
            nm.createNotificationChannel(progCh)
            nm.createNotificationChannel(doneCh)
        }
    }

    private fun showProgressNotification(context: Context, force: Boolean) {
        if (isAppInForeground) return
        val now = System.currentTimeMillis()
        if (!force && now - lastNotifUpdateMs < 500L) return
        lastNotifUpdateMs = now

        runCatching {
            ensureChannels(context)
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                7702,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelIntent = Intent(context, NyxEngineService::class.java).apply {
                action = NyxEngineService.ACTION_CANCEL_HD_STATUS
            }
            val cancelPi = PendingIntent.getService(
                context,
                7703,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val pct = uploadPercent.coerceIn(0, 100)
            val notif = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
                .setSmallIcon(R.drawable.ic_nyx_notif)
                .setContentTitle("Mengunggah Status HD ($pct%)")
                .setContentText(uploadStage)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, pct, pct <= 1)
                .setContentIntent(openPi)
                .addAction(0, "Batal", cancelPi)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, notif)
        }
    }

    private fun showDoneNotification(context: Context, title: String, body: String) {
        if (isAppInForeground) return
        runCatching {
            ensureChannels(context)
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                7702,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_DONE)
                .setSmallIcon(R.drawable.ic_nyx_notif)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, notif)
        }
    }

    private fun cancelNotification(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID)
        }
    }
}
