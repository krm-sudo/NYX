package com.app.nyx.data

import okhttp3.MultipartBody
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import android.widget.Toast
import android.webkit.MimeTypeMap
import android.content.Intent
import android.net.Uri
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import com.app.nyx.util.NyxVideoCompat
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class StatusPrivacyInfo(
    val ok: Boolean = false,
    val type: String = "",
    val count: Int = 0,
    val label: String = "",
    val error: String = ""
)

class NyxEngineClient(private val token: String) {
    private val apiDispatcher = okhttp3.Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 32
    }

    private val longPollDispatcher = okhttp3.Dispatcher().apply {
        maxRequests = 8
        maxRequestsPerHost = 8
    }

    private val http = OkHttpClient.Builder()
        .dispatcher(apiDispatcher)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val baseUrl = "http://127.0.0.1:$ENGINE_PORT"

    private val longPollHttp = http.newBuilder()
        .dispatcher(longPollDispatcher)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    suspend fun waitForUpdate(since: Long): Long? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/wait-update?since=$since")
                .header("X-Nyx-Token", token)
                .get()
                .build()
            val call = longPollHttp.newCall(req)
            val resp = suspendCancellableCoroutine<Response> { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                    override fun onResponse(call: Call, response: Response) {
                        if (cont.isActive) cont.resume(response) else response.close()
                    }
                })
            }
            resp.use { r ->
                if (!r.isSuccessful) return@withContext null
                val body = r.body?.string().orEmpty()
                JSONObject(body).optLong("seq", since)
            }
        } catch (_: Exception) {
            null
        }
    }


    suspend fun getStatus(): EngineStatus = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/status")
                .header("X-Nyx-Token", token)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext EngineStatus(engineReachable = false)
                val body = resp.body?.string().orEmpty()
                val obj = JSONObject(body)
                EngineStatus(
                    engineReachable = true,
                    connected = obj.optBoolean("connected", false),
                    loggedIn = obj.optBoolean("loggedIn", false),
                    jid = obj.optString("jid", ""),
                    pushName = obj.optString("pushName", ""),
                    pairingCode = obj.optString("pairingCode", ""),
                    lastError = obj.optString("lastError", ""),
                    messageCount = obj.optInt("messageCount", 0),
                    deletedCount = obj.optInt("deletedCount", 0),
                    viewOnceCount = obj.optInt("viewOnceCount", 0)
                )
            }
        } catch (_: Exception) {
            EngineStatus(engineReachable = false)
        }
    }

    suspend fun reconnect(dns: String, force: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject()
                .put("dns", dns)
                .put("force", force)
                .toString()
            val req = Request.Builder()
                .url("$baseUrl/reconnect")
                .header("X-Nyx-Token", token)
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { resp ->
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun requestPairCode(phone: String): PairResult = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().put("phone", phone).toString()
            val req = Request.Builder()
                .url("$baseUrl/pair")
                .header("X-Nyx-Token", token)
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                if (!resp.isSuccessful) {
                    val errMsg = obj?.optString("error").takeIf { !it.isNullOrBlank() }
                        ?: "Gagal meminta kode pairing (HTTP ${resp.code})."
                    return@withContext PairResult(ok = false, error = errMsg)
                }
                if (obj?.optBoolean("alreadyLoggedIn", false) == true) {
                    return@withContext PairResult(ok = true, alreadyLoggedIn = true)
                }
                val code = obj?.optString("code", "").orEmpty()
                if (code.isBlank()) {
                    return@withContext PairResult(ok = false, error = "Kode pairing kosong dari engine.")
                }
                PairResult(ok = true, code = code)
            }
        } catch (e: Exception) {
            PairResult(ok = false, error = "Engine NYX belum siap: ${e.message ?: "koneksi gagal"}")
        }
    }



    suspend fun sendMedia(
        context: Context,
        chatJid: String,
        uri: Uri,
        mediaType: String,
        caption: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: when (mediaType) {
                "image" -> "image/jpeg"
                "video" -> "video/mp4"
                else -> "application/octet-stream"
            }
            var fileName = "nyx_media"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val got = c.getString(idx)
                        if (!got.isNullOrBlank()) fileName = got
                    }
                }
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Gagal membuka file yang dipilih")
            require(bytes.isNotEmpty()) { "File kosong" }
            require(bytes.size <= 60 * 1024 * 1024) { "Ukuran file maksimal 60 MB" }

            val mediaBody = bytes.toRequestBody(mime.toMediaType())
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("chatJid", chatJid)
                .addFormDataPart("mediaType", mediaType)
                .addFormDataPart("caption", caption)
                .addFormDataPart("fileName", fileName)
                .addFormDataPart("mimeType", mime)
                .addFormDataPart("file", fileName, mediaBody)
                .build()

            val uploadClient = http.newBuilder()
                .writeTimeout(90, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .build()

            val req = Request.Builder()
                .url("$baseUrl/send-media")
                .header("X-Nyx-Token", token)
                .post(multipart)
                .build()

            uploadClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                    error(if (!err.isNullOrBlank()) err else "Gagal mengirim media (HTTP ${resp.code})")
                }
            }
        }
    }

    suspend fun getStatusPrivacy(): StatusPrivacyInfo = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/status-privacy")
                .header("X-Nyx-Token", token)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext StatusPrivacyInfo(
                        ok = false,
                        label = "Gagal membaca privasi WA",
                        error = "HTTP ${resp.code}"
                    )
                }
                val obj = JSONObject(resp.body?.string().orEmpty())
                StatusPrivacyInfo(
                    ok = obj.optBoolean("ok", false),
                    type = obj.optString("type", ""),
                    count = obj.optInt("count", 0),
                    label = obj.optString("label", ""),
                    error = obj.optString("error", "")
                )
            }
        } catch (e: Throwable) {
            StatusPrivacyInfo(
                ok = false,
                label = "Privasi WA belum terbaca",
                error = e.message.orEmpty()
            )
        }
    }

    suspend fun getPostStatusProgress(): Pair<String, Int>? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/post-status-progress")
                .header("X-Nyx-Token", token)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val obj = JSONObject(resp.body?.string().orEmpty())
                val stage = obj.optString("stage", "")
                val pct = obj.optInt("percent", 0).coerceIn(0, 100)
                stage to pct
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun postHdStatus(
        context: Context,
        uri: Uri,
        mediaType: String,
        caption: String,
        width: Int,
        height: Int,
        seconds: Int,
        thumbBytes: ByteArray,
        onLocalProgress: (Int) -> Unit = {},
        onStageChange: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: when (mediaType) {
                "video" -> "video/mp4"
                else -> "image/jpeg"
            }
            var fileName = if (mediaType == "video") "status_hd.mp4" else "status_hd.jpg"
            var fileSize = -1L
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0) {
                        val got = c.getString(nIdx)
                        if (!got.isNullOrBlank()) fileName = got
                    }
                    if (sIdx >= 0 && !c.isNull(sIdx)) {
                        fileSize = c.getLong(sIdx)
                    }
                }
            }
            if (fileSize > 64L * 1024L * 1024L) {
                error("Ukuran file maksimal 64 MB")
            }

            // Pre-stage selected media into app-private cache before upload so leaving NYX
            // to background can NEVER revoke or truncate Android Photo Picker content:// streams.
            val stageDir = File(context.cacheDir, "hd_status_tmp").apply { mkdirs() }
            val stagedFile = File(stageDir, "stage_${System.currentTimeMillis()}.bin")
            var compatFile: File? = null
            val maxBytes = 64L * 1024L * 1024L
            try {
                val input = resolver.openInputStream(uri)
                    ?: error("Gagal membuka file media")
                var copiedBytes = 0L
                var lastCopyPct = 0
                input.use { stream ->
                    stagedFile.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            copiedBytes += read
                            if (copiedBytes > maxBytes) {
                                error("Ukuran file maksimal 64 MB")
                            }
                            out.write(buf, 0, read)
                            if (fileSize > 0L) {
                                val pct = ((copiedBytes * 10L) / fileSize).toInt().coerceIn(1, 10)
                                if (pct > lastCopyPct) {
                                    lastCopyPct = pct
                                    onLocalProgress(pct)
                                }
                            }
                        }
                        out.flush()
                    }
                }
                val exactBytes = stagedFile.length()
                require(exactBytes > 0L) { "File media kosong" }
                if (fileSize > 0L && exactBytes != fileSize) {
                    error("File media terpotong saat disiapkan ($exactBytes/$fileSize byte). Coba pilih ulang medianya.")
                }

                var uploadFile = stagedFile
                var uploadMime = mime
                var uploadFileName = fileName
                if (mediaType == "video") {
                    val compat = NyxVideoCompat.ensureWhatsAppCompatible(
                        context = context,
                        stagedFile = stagedFile,
                        mimeHint = mime,
                        onTranscodeProgress = { pct ->
                            onStageChange("Menyesuaikan format video HD...")
                            onLocalProgress((10 + (pct * 6) / 100).coerceIn(10, 16))
                        }
                    )
                    if (compat.converted) {
                        compatFile = compat.file
                        uploadFile = compat.file
                        uploadMime = "video/mp4"
                        uploadFileName = "status_hd.mp4"
                    }
                }

                val uploadBytes = uploadFile.length()
                require(uploadBytes > 0L) { "File media kosong" }
                if (uploadBytes > maxBytes) {
                    error("Ukuran file maksimal 64 MB")
                }

                onStageChange("Mengirim media ke engine...")
                val contentMediaType = uploadMime.toMediaType()
                val streamingBody = object : RequestBody() {
                    override fun contentType(): MediaType = contentMediaType
                    override fun contentLength(): Long = uploadBytes
                    override fun writeTo(sink: BufferedSink) {
                        uploadFile.inputStream().use { stream ->
                            val buf = ByteArray(64 * 1024)
                            var sentBytes = 0L
                            var lastPct = 16
                            while (true) {
                                val read = stream.read(buf)
                                if (read <= 0) break
                                sink.write(buf, 0, read)
                                sentBytes += read
                                val pct = (16 + ((sentBytes * 5L) / uploadBytes).toInt()).coerceIn(16, 21)
                                if (pct > lastPct) {
                                    lastPct = pct
                                    onLocalProgress(pct)
                                }
                            }
                        }
                    }
                }

                val multipartBuilder = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("mediaType", mediaType)
                    .addFormDataPart("caption", caption)
                    .addFormDataPart("mimeType", uploadMime)
                    .addFormDataPart("width", width.coerceAtLeast(0).toString())
                    .addFormDataPart("height", height.coerceAtLeast(0).toString())
                    .addFormDataPart("seconds", seconds.coerceAtLeast(0).toString())
                    .addFormDataPart("expectedSize", uploadBytes.toString())
                    .addFormDataPart("file", uploadFileName, streamingBody)

                if (thumbBytes.isNotEmpty()) {
                    multipartBuilder.addFormDataPart(
                        "thumb",
                        "thumb.jpg",
                        thumbBytes.toRequestBody("image/jpeg".toMediaType())
                    )
                }

                val uploadClient = http.newBuilder()
                    .writeTimeout(180, TimeUnit.SECONDS)
                    .readTimeout(180, TimeUnit.SECONDS)
                    .build()

                val req = Request.Builder()
                    .url("$baseUrl/post-status")
                    .header("X-Nyx-Token", token)
                    .post(multipartBuilder.build())
                    .build()

                val call = uploadClient.newCall(req)
                val resp = suspendCancellableCoroutine<Response> { cont ->
                    cont.invokeOnCancellation { call.cancel() }
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (cont.isActive) cont.resumeWithException(e)
                        }
                        override fun onResponse(call: Call, response: Response) {
                            if (cont.isActive) cont.resume(response) else response.close()
                        }
                    })
                }
                resp.use { r ->
                    val raw = r.body?.string().orEmpty()
                    if (!r.isSuccessful) {
                        val err = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                        error(if (!err.isNullOrBlank()) err else "Gagal memposting status HD (HTTP ${r.code})")
                    }
                    val parsed = runCatching { JSONObject(raw) }.getOrNull()
                    val statusId = parsed?.optString("id", "").orEmpty()
                    if (statusId.isNotBlank()) {
                        NyxPostedStatusStore.add(context, statusId, caption, mediaType, thumbBytes)
                    }
                    parsed?.optString("diag", "").orEmpty()
                }
            } finally {
                runCatching { stagedFile.delete() }
                runCatching { compatFile?.delete() }
            }
        }
    }

    suspend fun revokeHdStatus(messageId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("id", messageId.trim()).toString()
            val revokeClient = http.newBuilder()
                .writeTimeout(45, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url("$baseUrl/revoke-status")
                .header("X-Nyx-Token", token)
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            try {
                revokeClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val err = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                        error(if (!err.isNullOrBlank()) err else "Gagal menghapus status HD (HTTP ${resp.code})")
                    }
                }
            } catch (ioe: IOException) {
                error("NYX Shield sedang mati atau koneksi terputus. Nyalakan Shield lalu coba hapus lagi.")
            }
        }
    }

    suspend fun sendMessage(
        chatJid: String,
        text: String,
        quotedId: String = "",
        quotedSender: String = "",
        quotedSenderJid: String = "",
        quotedText: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payloadObj = JSONObject()
                .put("chatJid", chatJid)
                .put("text", text)
            if (quotedId.isNotBlank()) {
                payloadObj.put("quotedId", quotedId)
                payloadObj.put("quotedSender", quotedSender)
                payloadObj.put("quotedSenderJid", quotedSenderJid)
                payloadObj.put("quotedText", quotedText)
            }
            val payload = payloadObj.toString()
            val req = Request.Builder()
                .url("$baseUrl/send")
                .header("X-Nyx-Token", token)
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    val err = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                    error(err.takeIf { !it.isNullOrBlank() } ?: "Gagal mengirim (HTTP ${resp.code})")
                }
            }
        }
    }

    suspend fun logout(): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/logout")
                .header("X-Nyx-Token", token)
                .post("{}".toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearHistory(): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/clear")
                .header("X-Nyx-Token", token)
                .post("{}".toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearChat(chatJid: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().put("chatJid", chatJid).toString()
            val req = Request.Builder()
                .url("$baseUrl/clear-chat")
                .header("X-Nyx-Token", token)
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getTempCacheBytes(): Long = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/temp-cache-stats")
                .header("X-Nyx-Token", token)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext -1L
                val o = JSONObject(resp.body?.string().orEmpty())
                o.optLong("bytes", 0L)
            }
        } catch (_: Exception) {
            -1L
        }
    }

    suspend fun clearTempCache(): Pair<Int, Long>? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/clear-temp-cache")
                .header("X-Nyx-Token", token)
                .post("{}".toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val o = JSONObject(resp.body?.string().orEmpty())
                o.optInt("deleted_count", 0) to o.optLong("freed_bytes", 0L)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getChats(): List<WaChatSummary> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/chats")
                .header("X-Nyx-Token", token)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            WaChatSummary(
                                chatJid = o.optString("chatJid"),
                                chatName = o.optString("chatName"),
                                lastText = o.optString("lastText"),
                                lastMediaType = o.optString("lastMediaType"),
                                lastTimestamp = o.optLong("lastTimestamp"),
                                totalCount = o.optInt("totalCount"),
                                deletedCount = o.optInt("deletedCount"),
                                viewOnceCount = o.optInt("viewOnceCount"),
                                unreadCount = o.optInt("unreadCount", 0),
                                avatarPath = o.optString("avatarPath", "")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun markChatRead(chatJid: String, timestamp: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject()
                .put("chatJid", chatJid)
                .put("timestamp", timestamp)
                .toString()
            val req = Request.Builder()
                .url("$baseUrl/mark-read")
                .header("X-Nyx-Token", token)
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getTypingStates(): Map<String, TypingState> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/typing")
                .header("X-Nyx-Token", token)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyMap()
                val arr = JSONArray(resp.body?.string().orEmpty())
                buildMap(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val jid = o.optString("chatJid")
                        if (jid.isNotBlank()) {
                            put(
                                jid,
                                TypingState(
                                    chatJid = jid,
                                    senderJid = o.optString("senderJid"),
                                    senderName = o.optString("senderName"),
                                    media = o.optString("media", "text"),
                                    updatedAt = o.optLong("updatedAt", 0L)
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }


    suspend fun getStatuses(): List<WaStatusItem> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$baseUrl/statuses")
                .header("X-Nyx-Token", token)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            WaStatusItem(
                                id = o.optString("id"),
                                senderJid = o.optString("senderJid"),
                                senderName = o.optString("senderName"),
                                text = o.optString("text"),
                                mediaType = o.optString("mediaType"),
                                mimeType = o.optString("mimeType"),
                                mediaPath = o.optString("mediaPath"),
                                isDeleted = o.optBoolean("isDeleted"),
                                timestamp = o.optLong("timestamp"),
                                avatarPath = o.optString("avatarPath", "")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getMessages(chatJid: String): List<WaMessage> = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(chatJid, "UTF-8")
        fetchMessageList("$baseUrl/messages?chatJid=$enc")
    }

    suspend fun getDeletedMessages(): List<WaMessage> = withContext(Dispatchers.IO) {
        fetchMessageList("$baseUrl/deleted")
    }

    suspend fun getViewOnceMedia(): List<WaMessage> = withContext(Dispatchers.IO) {
        fetchMessageList("$baseUrl/viewonce")
    }

    suspend fun searchMessages(query: String, chatJid: String = ""): List<WaMessage> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val enc = URLEncoder.encode(trimmed, "UTF-8")
        val chatParam = if (chatJid.isNotBlank()) "&chatJid=${URLEncoder.encode(chatJid, "UTF-8")}" else ""
        fetchMessageList("$baseUrl/search?q=$enc$chatParam")
    }

    private fun fetchMessageList(url: String): List<WaMessage> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("X-Nyx-Token", token)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            WaMessage(
                                id = o.optString("id"),
                                chatJid = o.optString("chatJid"),
                                chatName = o.optString("chatName"),
                                senderJid = o.optString("senderJid"),
                                senderName = o.optString("senderName"),
                                isFromMe = o.optBoolean("isFromMe"),
                                text = o.optString("text"),
                                mediaType = o.optString("mediaType"),
                                mimeType = o.optString("mimeType"),
                                mediaPath = o.optString("mediaPath"),
                                isViewOnce = o.optBoolean("isViewOnce"),
                                isDeleted = o.optBoolean("isDeleted"),
                                deletedAt = o.optLong("deletedAt"),
                                timestamp = o.optLong("timestamp"),
                                quotedId = o.optString("quotedId"),
                                quotedSender = o.optString("quotedSender"),
                                quotedText = o.optString("quotedText"),
                                reactions = o.optString("reactions", ""),
                                audioDuration = o.optInt("audioDuration", 0),
                                isPtt = o.optBoolean("isPtt", false),
                                audioWaveform = o.optString("audioWaveform", ""),
                                mentionsJson = o.optString("mentionsJson", "")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val ENGINE_PORT = 19847
        private const val PREF_SAVED_MEDIA = "nyx_saved_media"
        private const val KEY_SAVED_IDS = "saved_ids"

        fun getSavedMediaIds(context: Context): Set<String> {
            val prefs = context.getSharedPreferences(PREF_SAVED_MEDIA, Context.MODE_PRIVATE)
            return prefs.getStringSet(KEY_SAVED_IDS, emptySet())?.toSet() ?: emptySet()
        }

        fun isMediaSaved(context: Context, msgId: String): Boolean =
            msgId in getSavedMediaIds(context)

        fun markMediaSaved(context: Context, msgId: String) {
            if (msgId.isBlank()) return
            val prefs = context.getSharedPreferences(PREF_SAVED_MEDIA, Context.MODE_PRIVATE)
            val current = prefs.getStringSet(KEY_SAVED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
            current.add(msgId)
            prefs.edit().putStringSet(KEY_SAVED_IDS, current).apply()
        }

        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        /**
         * Exports a decrypted local View-Once/media file into Android public Gallery / Downloads
         * (Pictures/NYX, Movies/NYX, Music/NYX, or Download/NYX) via MediaStore.
         */
        suspend fun saveMediaToGallery(context: Context, msg: WaMessage): Result<String> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val src = File(msg.mediaPath)
                    require(src.exists() && src.length() > 0L) {
                        "File media belum tersedia atau sudah dihapus dari cache."
                    }

                    val ext = src.extension.ifBlank {
                        when (msg.mediaType) {
                            "image" -> "jpg"
                            "video" -> "mp4"
                            "audio" -> "ogg"
                            "sticker" -> "webp"
                            else -> "bin"
                        }
                    }
                    val safePrefix = if (msg.isViewOnce) "NYX_VO" else "NYX"
                    val displayName = "${safePrefix}_${msg.timestamp}.$ext"
                    val mime = msg.mimeType.ifBlank {
                        when (msg.mediaType) {
                            "image" -> "image/jpeg"
                            "video" -> "video/mp4"
                            "audio" -> "audio/ogg"
                            "sticker" -> "image/webp"
                            else -> "application/octet-stream"
                        }
                    }

                    val resolver = context.contentResolver
                    val (collectionUri, relDir) = when (msg.mediaType) {
                        "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/NYX"
                        "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/NYX"
                        "image", "sticker" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/NYX"
                        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/NYX"
                        } else {
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/NYX"
                        }
                    }

                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mime)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                    }

                    val uri = resolver.insert(collectionUri, values)
                        ?: error("Gagal membuat entry MediaStore.")

                    resolver.openOutputStream(uri)?.use { out ->
                        src.inputStream().use { input -> input.copyTo(out) }
                    } ?: error("Gagal menulis file ke Galeri.")

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val done = ContentValues().apply {
                            put(MediaStore.MediaColumns.IS_PENDING, 0)
                        }
                        resolver.update(uri, done, null, null)
                    }

                    markMediaSaved(context, msg.id)
                    "$relDir/$displayName"
                }
            }

        suspend fun saveStatusToGallery(context: Context, status: WaStatusItem): Result<String> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val src = File(status.mediaPath)
                    require(src.exists() && src.length() > 0L) {
                        "File status belum tersedia di cache."
                    }
                    val ext = src.extension.ifBlank {
                        when (status.mediaType) {
                            "video" -> "mp4"
                            "audio" -> "ogg"
                            else -> "jpg"
                        }
                    }
                    val displayName = "NYX_STATUS_${status.timestamp}.$ext"
                    val mime = status.mimeType.ifBlank {
                        when (status.mediaType) {
                            "video" -> "video/mp4"
                            "audio" -> "audio/ogg"
                            else -> "image/jpeg"
                        }
                    }
                    val resolver = context.contentResolver
                    val (collectionUri, relDir) = when (status.mediaType) {
                        "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/NYX"
                        "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/NYX"
                        else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/NYX"
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mime)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                    }
                    val uri = resolver.insert(collectionUri, values)
                        ?: error("Gagal membuat entry MediaStore.")
                    resolver.openOutputStream(uri)?.use { out ->
                        src.inputStream().use { input -> input.copyTo(out) }
                    } ?: error("Gagal menulis file status ke Galeri.")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val done = ContentValues().apply {
                            put(MediaStore.MediaColumns.IS_PENDING, 0)
                        }
                        resolver.update(uri, done, null, null)
                    }
                    markMediaSaved(context, status.id)
                    "$relDir/$displayName"
                }
            }
    }
}


suspend fun saveStatusToGallery(
    context: Context,
    mediaPath: String,
    mediaType: String,
    mimeTypeHint: String = "",
    preferredName: String = ""
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val src = File(mediaPath)
        require(src.exists() && src.length() > 0L) {
            "File belum tersedia di penyimpanan lokal."
        }
        val ext = src.extension.ifBlank {
            when (mediaType) {
                "video" -> "mp4"
                "audio" -> "ogg"
                "document" -> "bin"
                else -> "jpg"
            }
        }
        val cleanPref = preferredName.trim().replace(Regex("[^A-Za-z0-9._ ()-]"), "_")
        val displayName = if (mediaType == "document" && cleanPref.isNotBlank()) {
            if (cleanPref.contains('.')) cleanPref else "$cleanPref.$ext"
        } else {
            "NYX_${System.currentTimeMillis()}.$ext"
        }
        val mime = when {
            mimeTypeHint.isNotBlank() && mimeTypeHint != "application/octet-stream" -> mimeTypeHint
            mediaType == "video" -> "video/mp4"
            mediaType == "audio" -> "audio/ogg"
            mediaType == "document" -> MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(ext.lowercase()) ?: "application/octet-stream"
            else -> "image/jpeg"
        }

        if (mediaType == "document") {
            val relDir = "${Environment.DIRECTORY_DOWNLOADS}/NYX"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Gagal membuat file di Download/NYX.")
                resolver.openOutputStream(uri)?.use { out ->
                    src.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Gagal menulis file ke Download/NYX.")
                val done = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
                return@runCatching "$relDir/$displayName"
            } else {
                @Suppress("DEPRECATION")
                val dlDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "NYX"
                ).apply { mkdirs() }
                val dest = File(dlDir, displayName)
                src.inputStream().use { input -> dest.outputStream().use { out -> input.copyTo(out) } }
                return@runCatching "$relDir/$displayName"
            }
        }

        val resolver = context.contentResolver
        val (collectionUri, relDir) = when (mediaType) {
            "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/NYX"
            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/NYX"
            else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/NYX"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collectionUri, values)
            ?: error("Gagal membuat entry MediaStore.")
        resolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { input -> input.copyTo(out) }
        } ?: error("Gagal menulis file ke Galeri.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
        }
        "$relDir/$displayName"
    }
}

fun openDocumentExternally(context: Context, mediaPath: String, mimeTypeHint: String = "") {
    val file = File(mediaPath)
    if (!file.exists() || file.length() == 0L) {
        Toast.makeText(context, "File belum tersedia di penyimpanan lokal", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val ext = file.extension.lowercase()
        val mime = when {
            mimeTypeHint.isNotBlank() && mimeTypeHint != "application/octet-stream" -> mimeTypeHint
            ext.isNotBlank() -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            else -> "*/*"
        }
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(viewIntent, "Buka file dengan"))
    }.onFailure {
        Toast.makeText(context, "Tidak ada aplikasi untuk membuka file ini. Ketuk ikon unduh untuk simpan ke Download/NYX.", Toast.LENGTH_LONG).show()
    }
}
