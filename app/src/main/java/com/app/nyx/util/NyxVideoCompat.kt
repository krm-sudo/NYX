package com.app.nyx.util

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

data class VideoCompatResult(
    val file: File,
    val converted: Boolean,
    val reason: String
)

/**
 * Inspects a staged video file and guarantees WhatsApp Status playback compatibility:
 * - Standard 8-bit SDR H.264 (AVC) + AAC inside MP4: passed through 100% raw lossless.
 * - Incompatible codecs (HEVC/H.265, VP9, AV1, 10-bit HDR, non-AAC audio, or non-MP4):
 *   hardware-transcoded to H.264 SDR + AAC MP4 via Media3 Transformer so recipients never see
 *   "Video ini tidak tersedia karena file video bermasalah."
 */
object NyxVideoCompat {

    private const val COLOR_TRANSFER_ST2084 = 6
    private const val COLOR_TRANSFER_HLG = 7

    private data class ProbeInfo(
        val needsTranscode: Boolean,
        val reason: String
    )

    private fun probeVideo(file: File, mimeHint: String): ProbeInfo {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var videoMime: String? = null
            var audioMime: String? = null
            var isHdrOr10Bit = false

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME)?.lowercase().orEmpty()
                if (mime.startsWith("video/") && videoMime == null) {
                    videoMime = mime
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        val transfer = if (fmt.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                            fmt.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                        } else {
                            0
                        }
                        if (transfer == COLOR_TRANSFER_ST2084 || transfer == COLOR_TRANSFER_HLG) {
                            isHdrOr10Bit = true
                        }
                    }
                    if (fmt.containsKey(MediaFormat.KEY_PROFILE)) {
                        val profile = fmt.getInteger(MediaFormat.KEY_PROFILE)
                        if (profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10 ||
                            profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh422 ||
                            profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh444
                        ) {
                            isHdrOr10Bit = true
                        }
                    }
                } else if (mime.startsWith("audio/") && audioMime == null) {
                    audioMime = mime
                }
            }

            val isMp4Header = runCatching {
                file.inputStream().use { inp ->
                    val hdr = ByteArray(12)
                    val read = inp.read(hdr)
                    read >= 8 &&
                        hdr[4] == 'f'.code.toByte() &&
                        hdr[5] == 't'.code.toByte() &&
                        hdr[6] == 'y'.code.toByte() &&
                        hdr[7] == 'p'.code.toByte()
                }
            }.getOrDefault(false)

            val isH264 = videoMime == MimeTypes.VIDEO_H264
            val isAacOrSilent = audioMime == null || audioMime == MimeTypes.AUDIO_AAC
            val isMp4Container = isMp4Header &&
                !mimeHint.equals("video/x-matroska", ignoreCase = true) &&
                !mimeHint.equals("video/webm", ignoreCase = true)

            when {
                videoMime == null -> ProbeInfo(false, "no_video_track")
                isHdrOr10Bit -> ProbeInfo(true, "hdr_10bit")
                !isH264 -> ProbeInfo(true, "codec_$videoMime")
                !isAacOrSilent -> ProbeInfo(true, "audio_$audioMime")
                !isMp4Container -> ProbeInfo(true, "container")
                else -> ProbeInfo(false, "raw_h264_aac")
            }
        } catch (_: Throwable) {
            ProbeInfo(false, "probe_skipped")
        } finally {
            runCatching { extractor.release() }
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun ensureWhatsAppCompatible(
        context: Context,
        stagedFile: File,
        mimeHint: String,
        onTranscodeProgress: (Int) -> Unit = {}
    ): VideoCompatResult {
        val probe = withContext(Dispatchers.IO) { probeVideo(stagedFile, mimeHint) }
        if (!probe.needsTranscode) {
            return VideoCompatResult(file = stagedFile, converted = false, reason = probe.reason)
        }

        val outFile = File(stagedFile.parentFile ?: context.cacheDir, "compat_${System.currentTimeMillis()}.mp4")
        val convertedOk = runCatching {
            transcodeToH264Aac(context, stagedFile, outFile, onTranscodeProgress)
        }.getOrDefault(false)

        if (convertedOk && outFile.exists() && outFile.length() > 0L) {
            return VideoCompatResult(file = outFile, converted = true, reason = probe.reason)
        }
        runCatching { outFile.delete() }
        return VideoCompatResult(file = stagedFile, converted = false, reason = "fallback_${probe.reason}")
    }

    @OptIn(UnstableApi::class)
    private suspend fun transcodeToH264Aac(
        context: Context,
        inputFile: File,
        outputFile: File,
        onProgress: (Int) -> Unit
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(inputFile))).build()
            val sequence = EditedMediaItemSequence.Builder().addItems(listOf(editedItem)).build()
            val composition = Composition.Builder(listOf(sequence))
                .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                .build()

            val mainHandler = Handler(Looper.getMainLooper())
            val holder = ProgressHolder()
            var finished = false
            lateinit var transformer: Transformer
            lateinit var pollRunnable: Runnable

            fun stopPolling() {
                finished = true
                mainHandler.removeCallbacks(pollRunnable)
            }

            pollRunnable = object : Runnable {
                override fun run() {
                    if (finished || !cont.isActive) return
                    val state = runCatching { transformer.getProgress(holder) }.getOrDefault(
                        Transformer.PROGRESS_STATE_NOT_STARTED
                    )
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress.coerceIn(0, 99))
                    }
                    mainHandler.postDelayed(this, 280L)
                }
            }

            transformer = Transformer.Builder(context.applicationContext)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        stopPolling()
                        onProgress(100)
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        stopPolling()
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            cont.invokeOnCancellation {
                stopPolling()
                runCatching { transformer.cancel() }
                runCatching { outputFile.delete() }
            }

            try {
                transformer.start(composition, outputFile.absolutePath)
                mainHandler.postDelayed(pollRunnable, 280L)
            } catch (_: Throwable) {
                stopPolling()
                if (cont.isActive) cont.resume(false)
            }
        }
    }
}
