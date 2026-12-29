package com.app.nyx.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PostedHdStatus(
    val id: String,
    val caption: String,
    val mediaType: String,
    val timestampMs: Long,
    val thumbPath: String = ""
)

/**
 * Lightweight 24-hour local history of HD Statuses posted via NYX.
 * Stores the exact message ID and a small local JPEG thumbnail returned/captured
 * during /post-status so the user can identify and cleanly revoke a NYX-posted
 * status from the same linked-device @lid identity.
 */
object NyxPostedStatusStore {

    private const val PREF_NAME = "nyx_posted_hd_statuses"
    private const val KEY_ITEMS = "items_json"
    private const val THUMB_DIR_NAME = "nyx_posted_thumbs"
    private const val TTL_MS = 24L * 60L * 60L * 1000L
    private const val MAX_ITEMS = 30

    private fun thumbDir(context: Context): File =
        File(context.applicationContext.filesDir, THUMB_DIR_NAME).apply { mkdirs() }

    @Synchronized
    fun add(
        context: Context,
        id: String,
        caption: String,
        mediaType: String,
        thumbBytes: ByteArray = ByteArray(0)
    ) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val now = System.currentTimeMillis()
        var savedThumbPath = ""
        if (thumbBytes.isNotEmpty()) {
            runCatching {
                val safeName = cleanId.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val outFile = File(thumbDir(context), "$safeName.jpg")
                outFile.writeBytes(thumbBytes)
                if (outFile.exists() && outFile.length() > 0L) {
                    savedThumbPath = outFile.absolutePath
                }
            }
        }
        val current = loadPruned(context, now).filterNot { it.id == cleanId }.toMutableList()
        current.add(
            0,
            PostedHdStatus(
                id = cleanId,
                caption = caption.trim(),
                mediaType = mediaType,
                timestampMs = now,
                thumbPath = savedThumbPath
            )
        )
        val trimmed = current.take(MAX_ITEMS)
        if (current.size > MAX_ITEMS) {
            current.drop(MAX_ITEMS).forEach { deleteThumb(it.thumbPath) }
        }
        save(context, trimmed)
    }

    @Synchronized
    fun listActive(context: Context): List<PostedHdStatus> {
        val now = System.currentTimeMillis()
        val active = loadPruned(context, now)
        save(context, active)
        return active
    }

    @Synchronized
    fun remove(context: Context, id: String) {
        val now = System.currentTimeMillis()
        val current = loadPruned(context, now)
        current.filter { it.id == id }.forEach { deleteThumb(it.thumbPath) }
        val updated = current.filterNot { it.id == id }
        save(context, updated)
    }

    private fun deleteThumb(path: String) {
        if (path.isNotBlank()) {
            runCatching { File(path).delete() }
        }
    }

    private fun loadPruned(context: Context, nowMs: Long): List<PostedHdStatus> {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<PostedHdStatus>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val ts = obj.optLong("timestampMs", 0L)
                val thumbPath = obj.optString("thumbPath", "")
                if (id.isNotEmpty() && nowMs - ts in 0L..TTL_MS) {
                    list.add(
                        PostedHdStatus(
                            id = id,
                            caption = obj.optString("caption", ""),
                            mediaType = obj.optString("mediaType", "image"),
                            timestampMs = ts,
                            thumbPath = thumbPath
                        )
                    )
                } else {
                    deleteThumb(thumbPath)
                }
            }
            list.sortedByDescending { it.timestampMs }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, items: List<PostedHdStatus>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("caption", item.caption)
                    .put("mediaType", item.mediaType)
                    .put("timestampMs", item.timestampMs)
                    .put("thumbPath", item.thumbPath)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }
}
