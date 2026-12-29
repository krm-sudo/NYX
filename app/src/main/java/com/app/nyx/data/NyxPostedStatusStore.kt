package com.app.nyx.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class PostedHdStatus(
    val id: String,
    val caption: String,
    val mediaType: String,
    val timestampMs: Long
)

/**
 * Lightweight 24-hour local history of HD Statuses posted via NYX.
 * Stores the exact message ID returned by /post-status so the user can revoke
 * a NYX-posted status cleanly from the same linked-device @lid identity.
 */
object NyxPostedStatusStore {

    private const val PREF_NAME = "nyx_posted_hd_statuses"
    private const val KEY_ITEMS = "items_json"
    private const val TTL_MS = 24L * 60L * 60L * 1000L
    private const val MAX_ITEMS = 30

    @Synchronized
    fun add(context: Context, id: String, caption: String, mediaType: String) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val now = System.currentTimeMillis()
        val current = loadPruned(context, now).filterNot { it.id == cleanId }.toMutableList()
        current.add(
            0,
            PostedHdStatus(
                id = cleanId,
                caption = caption.trim(),
                mediaType = mediaType,
                timestampMs = now
            )
        )
        save(context, current.take(MAX_ITEMS))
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
        val updated = loadPruned(context, now).filterNot { it.id == id }
        save(context, updated)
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
                if (id.isNotEmpty() && nowMs - ts in 0L..TTL_MS) {
                    list.add(
                        PostedHdStatus(
                            id = id,
                            caption = obj.optString("caption", ""),
                            mediaType = obj.optString("mediaType", "image"),
                            timestampMs = ts
                        )
                    )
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
            )
        }
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }
}
