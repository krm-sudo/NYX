package com.app.nyx.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Direct read-only SQLite fallback against filesDir/nyx_engine/nyx_vault.db.
 * Keeps all captured chats, deleted messages, and View-Once media fully visible
 * even when NYX Shield (libnyx_engine.so) is turned OFF to save battery.
 */
object NyxVaultFallback {

    private fun openReadOnly(context: Context): SQLiteDatabase? {
        val dbFile = File(File(context.filesDir, "nyx_engine"), "nyx_vault.db")
        if (!dbFile.exists() || dbFile.length() == 0L) return null
        return runCatching {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
        }.getOrNull()
    }

    data class SavedWaSession(
        val loggedIn: Boolean,
        val jid: String = "",
        val pushName: String = ""
    )

    suspend fun readSavedWaSession(context: Context): SavedWaSession = withContext(Dispatchers.IO) {
        val waFile = File(File(context.filesDir, "nyx_engine"), "nyx_wa_session.db")
        if (!waFile.exists() || waFile.length() == 0L) return@withContext SavedWaSession(false)
        val db = runCatching {
            SQLiteDatabase.openDatabase(
                waFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
        }.getOrNull() ?: return@withContext SavedWaSession(false)
        db.use { sql ->
            runCatching {
                sql.rawQuery(
                    "SELECT jid, push_name FROM whatsmeow_device WHERE jid IS NOT NULL AND jid != '' LIMIT 1",
                    null
                ).use { c ->
                    if (c.moveToFirst()) {
                        return@withContext SavedWaSession(
                            loggedIn = true,
                            jid = c.getString(0) ?: "",
                            pushName = c.getString(1) ?: ""
                        )
                    }
                }
            }.onFailure {
                runCatching {
                    sql.rawQuery(
                        "SELECT jid FROM whatsmeow_device WHERE jid IS NOT NULL AND jid != '' LIMIT 1",
                        null
                    ).use { c ->
                        if (c.moveToFirst()) {
                            return@withContext SavedWaSession(
                                loggedIn = true,
                                jid = c.getString(0) ?: ""
                            )
                        }
                    }
                }
            }
        }
        SavedWaSession(false)
    }

    suspend fun hasSavedWaSession(context: Context): Boolean = readSavedWaSession(context).loggedIn

    suspend fun readChats(context: Context): List<WaChatSummary> = withContext(Dispatchers.IO) {
        val db = openReadOnly(context) ?: return@withContext emptyList()
        val avatarDir = File(File(context.filesDir, "nyx_engine"), "avatars")
        db.use { sql ->
            runCatching {
                val out = mutableListOf<WaChatSummary>()
                sql.rawQuery(
                    """
                    SELECT
                        m.chat_jid,
                        COALESCE(
                    (SELECT chat_name FROM messages WHERE chat_jid = m.chat_jid AND chat_name != '' AND chat_name NOT LIKE '+%' AND chat_name NOT LIKE '%@%' ORDER BY timestamp DESC LIMIT 1),
                    (SELECT chat_name FROM messages WHERE chat_jid = m.chat_jid AND chat_name != '' ORDER BY timestamp DESC LIMIT 1),
                    m.chat_jid
                ),
                        COALESCE((SELECT text FROM messages WHERE chat_jid = m.chat_jid ORDER BY timestamp DESC LIMIT 1), ''),
                        COALESCE((SELECT media_type FROM messages WHERE chat_jid = m.chat_jid ORDER BY timestamp DESC LIMIT 1), ''),
                        MAX(m.timestamp) AS last_ts,
                        COUNT(*) AS total_cnt,
                        SUM(CASE WHEN m.is_deleted = 1 THEN 1 ELSE 0 END) AS del_cnt,
                        SUM(CASE WHEN m.is_view_once = 1 THEN 1 ELSE 0 END) AS vo_cnt
                    FROM messages m
                    GROUP BY m.chat_jid
                    ORDER BY last_ts DESC
                    LIMIT 200
                    """.trimIndent(),
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        val jid = c.getString(0) ?: continue
                        val avPath = findAvatar(avatarDir, jid)
                        out.add(
                            WaChatSummary(
                                chatJid = jid,
                                chatName = c.getString(1) ?: jid,
                                lastText = c.getString(2) ?: "",
                                lastMediaType = c.getString(3) ?: "",
                                lastTimestamp = c.getLong(4),
                                totalCount = c.getInt(5),
                                deletedCount = c.getInt(6),
                                viewOnceCount = c.getInt(7),
                                avatarPath = avPath
                            )
                        )
                    }
                }
                out
            }.getOrDefault(emptyList())
        }
    }


    suspend fun readStatuses(context: Context): List<WaStatusItem> = withContext(Dispatchers.IO) {
        val db = openReadOnly(context) ?: return@withContext emptyList()
        val avatarDir = File(File(context.filesDir, "nyx_engine"), "avatars")
        val cutoff = System.currentTimeMillis() - 48L * 60L * 60L * 1000L
        db.use { sql ->
            runCatching {
                val out = mutableListOf<WaStatusItem>()
                sql.rawQuery(
                    "SELECT id, sender_jid, sender_name, text, media_type, mime_type, media_path, is_deleted, timestamp FROM statuses WHERE timestamp >= ? ORDER BY timestamp DESC LIMIT 150",
                    arrayOf(cutoff.toString())
                ).use { c ->
                    while (c.moveToNext()) {
                        val senderJid = c.getString(1) ?: continue
                        out.add(
                            WaStatusItem(
                                id = c.getString(0) ?: "",
                                senderJid = senderJid,
                                senderName = c.getString(2) ?: senderJid,
                                text = c.getString(3) ?: "",
                                mediaType = c.getString(4) ?: "",
                                mimeType = c.getString(5) ?: "",
                                mediaPath = c.getString(6) ?: "",
                                isDeleted = c.getInt(7) == 1,
                                timestamp = c.getLong(8),
                                avatarPath = findAvatar(avatarDir, senderJid)
                            )
                        )
                    }
                }
                out
            }.getOrDefault(emptyList())
        }
    }

    suspend fun readMessages(context: Context, chatJid: String): List<WaMessage> = withContext(Dispatchers.IO) {
        queryMessages(
            context,
            "SELECT id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, COALESCE(quoted_id,''), COALESCE(quoted_sender,''), COALESCE(quoted_text,'') FROM messages WHERE chat_jid = ? ORDER BY timestamp ASC LIMIT 500",
            arrayOf(chatJid)
        )
    }

    suspend fun readDeleted(context: Context): List<WaMessage> = withContext(Dispatchers.IO) {
        queryMessages(
            context,
            "SELECT id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, COALESCE(quoted_id,''), COALESCE(quoted_sender,''), COALESCE(quoted_text,'') FROM messages WHERE is_deleted = 1 ORDER BY deleted_at DESC, timestamp DESC LIMIT 300",
            null
        )
    }

    suspend fun readViewOnce(context: Context): List<WaMessage> = withContext(Dispatchers.IO) {
        queryMessages(
            context,
            "SELECT id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, COALESCE(quoted_id,''), COALESCE(quoted_sender,''), COALESCE(quoted_text,'') FROM messages WHERE is_view_once = 1 ORDER BY timestamp DESC LIMIT 300",
            null
        )
    }

    suspend fun searchMessages(context: Context, query: String): List<WaMessage> = withContext(Dispatchers.IO) {
        val like = "%$query%"
        queryMessages(
            context,
            "SELECT id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, COALESCE(quoted_id,''), COALESCE(quoted_sender,''), COALESCE(quoted_text,'') FROM messages WHERE text LIKE ? OR chat_name LIKE ? OR sender_name LIKE ? ORDER BY timestamp DESC LIMIT 200",
            arrayOf(like, like, like)
        )
    }

    suspend fun readCounts(context: Context): Triple<Int, Int, Int> = withContext(Dispatchers.IO) {
        val db = openReadOnly(context) ?: return@withContext Triple(0, 0, 0)
        db.use { sql ->
            runCatching {
                sql.rawQuery(
                    "SELECT COUNT(*), COALESCE(SUM(CASE WHEN is_deleted=1 THEN 1 ELSE 0 END),0), COALESCE(SUM(CASE WHEN is_view_once=1 THEN 1 ELSE 0 END),0) FROM messages",
                    null
                ).use { c ->
                    if (c.moveToFirst()) Triple(c.getInt(0), c.getInt(1), c.getInt(2))
                    else Triple(0, 0, 0)
                }
            }.getOrDefault(Triple(0, 0, 0))
        }
    }

    private fun queryMessages(context: Context, sqlQuery: String, args: Array<String>?): List<WaMessage> {
        val db = openReadOnly(context) ?: return emptyList()
        return db.use { sql ->
            runCatching {
                val out = mutableListOf<WaMessage>()
                sql.rawQuery(sqlQuery, args).use { c ->
                    while (c.moveToNext()) {
                        out.add(
                            WaMessage(
                                id = c.getString(0) ?: "",
                                chatJid = c.getString(1) ?: "",
                                chatName = c.getString(2) ?: "",
                                senderJid = c.getString(3) ?: "",
                                senderName = c.getString(4) ?: "",
                                isFromMe = c.getInt(5) == 1,
                                text = c.getString(6) ?: "",
                                mediaType = c.getString(7) ?: "",
                                mimeType = c.getString(8) ?: "",
                                mediaPath = c.getString(9) ?: "",
                                isViewOnce = c.getInt(10) == 1,
                                isDeleted = c.getInt(11) == 1,
                                deletedAt = c.getLong(12),
                                timestamp = c.getLong(13),
                                quotedId = if (c.columnCount > 14) c.getString(14) ?: "" else "",
                                quotedSender = if (c.columnCount > 15) c.getString(15) ?: "" else "",
                                quotedText = if (c.columnCount > 16) c.getString(16) ?: "" else ""
                            )
                        )
                    }
                }
                out
            }.getOrDefault(emptyList())
        }
    }

    private fun findAvatar(avatarDir: File, jid: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-1")
            .digest(jid.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val candidates = listOf(
            File(avatarDir, "${digest}_hd.jpg"),
            File(avatarDir, "$digest.jpg"),
            File(
                File(
                    android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_DOCUMENTS
                    ),
                    "NYX/avatars"
                ),
                "${digest}_hd.jpg"
            ),
            File(
                File(
                    android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_DOCUMENTS
                    ),
                    "NYX/avatars"
                ),
                "$digest.jpg"
            )
        )
        for (f in candidates) {
            if (f.exists() && f.length() > 100L) return f.absolutePath
        }
        return ""
    }

    private fun openReadWrite(context: Context): SQLiteDatabase? {
        val dbFile = File(File(context.filesDir, "nyx_engine"), "nyx_vault.db")
        if (!dbFile.exists() || dbFile.length() == 0L) return null
        return runCatching {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
        }.getOrNull()
    }

    suspend fun deleteMessage(context: Context, msgId: String, mediaPath: String) = withContext(Dispatchers.IO) {
        if (mediaPath.isNotBlank()) {
            runCatching { File(mediaPath).delete() }
        }
        val db = openReadWrite(context) ?: return@withContext
        db.use { sql ->
            runCatching { sql.delete("messages", "id = ?", arrayOf(msgId)) }
        }
        runCatching { NyxAutoVault.autoSyncToExternal(context) }
    }

    suspend fun clearDeletedHistory(context: Context) = withContext(Dispatchers.IO) {
        val db = openReadWrite(context) ?: return@withContext
        db.use { sql ->
            runCatching {
                sql.rawQuery("SELECT media_path FROM messages WHERE is_deleted = 1 AND media_path != ''", null).use { c ->
                    while (c.moveToNext()) {
                        val p = c.getString(0) ?: ""
                        if (p.isNotBlank()) runCatching { File(p).delete() }
                    }
                }
                sql.delete("messages", "is_deleted = 1", null)
            }
        }
        runCatching { NyxAutoVault.autoSyncToExternal(context) }
    }

    suspend fun clearMediaHistory(context: Context, viewOnceOnly: Boolean) = withContext(Dispatchers.IO) {
        val db = openReadWrite(context) ?: return@withContext
        val where = if (viewOnceOnly) "is_view_once = 1 AND media_path != ''" else "media_path != ''"
        db.use { sql ->
            runCatching {
                sql.rawQuery("SELECT media_path FROM messages WHERE $where", null).use { c ->
                    while (c.moveToNext()) {
                        val p = c.getString(0) ?: ""
                        if (p.isNotBlank()) runCatching { File(p).delete() }
                    }
                }
                sql.delete("messages", where, null)
            }
        }
        runCatching { NyxAutoVault.autoSyncToExternal(context) }
    }

    suspend fun deleteMessagesByIds(context: Context, items: List<Pair<String, String>>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        items.forEach { (_, path) ->
            if (path.isNotBlank()) runCatching { File(path).delete() }
        }
        val db = openReadWrite(context) ?: return@withContext
        db.use { sql ->
            runCatching {
                items.forEach { (id, _) ->
                    sql.delete("messages", "id = ?", arrayOf(id))
                }
            }
        }
        runCatching { NyxAutoVault.autoSyncToExternal(context) }
    }

    suspend fun deleteChat(context: Context, chatJid: String) = withContext(Dispatchers.IO) {
        val db = openReadWrite(context) ?: return@withContext
        db.use { sql ->
            runCatching {
                sql.rawQuery("SELECT media_path FROM messages WHERE chat_jid = ? AND media_path != ''", arrayOf(chatJid)).use { c ->
                    while (c.moveToNext()) {
                        val p = c.getString(0) ?: ""
                        if (p.isNotBlank()) runCatching { File(p).delete() }
                    }
                }
                sql.delete("messages", "chat_jid = ?", arrayOf(chatJid))
            }
        }
        runCatching { NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true) }
    }
}
