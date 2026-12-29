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
                val hasReadState = runCatching {
                    sql.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name='chat_read_state'",
                        null
                    ).use { it.moveToFirst() }
                }.getOrDefault(false)
                val hasSavedChats = runCatching {
                    sql.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name='saved_chats'",
                        null
                    ).use { it.moveToFirst() }
                }.getOrDefault(false)
                val unreadExpr = if (hasReadState) {
                    """
                    COALESCE((SELECT SUM(CASE WHEN is_from_me = 0 AND timestamp > MAX(
                        COALESCE((SELECT last_read_ts FROM chat_read_state WHERE chat_jid = c.chat_jid), 0),
                        COALESCE((SELECT MAX(timestamp) FROM messages WHERE chat_jid = c.chat_jid AND is_from_me = 1), 0)
                    ) THEN 1 ELSE 0 END) FROM messages WHERE chat_jid = c.chat_jid), 0) AS unread_cnt
                    """.trimIndent()
                } else {
                    """
                    COALESCE((SELECT SUM(CASE WHEN is_from_me = 0 AND timestamp > COALESCE(
                        (SELECT MAX(timestamp) FROM messages WHERE chat_jid = c.chat_jid AND is_from_me = 1), 0
                    ) THEN 1 ELSE 0 END) FROM messages WHERE chat_jid = c.chat_jid), 0) AS unread_cnt
                    """.trimIndent()
                }
                val fromClause = if (hasSavedChats) {
                    "(SELECT chat_jid FROM messages UNION SELECT chat_jid FROM saved_chats) c"
                } else {
                    "(SELECT DISTINCT chat_jid FROM messages) c"
                }
                val savedNameExpr = if (hasSavedChats) {
                    "NULLIF((SELECT chat_name FROM saved_chats WHERE chat_jid = c.chat_jid), ''),"
                } else ""
                val lastTsExpr = if (hasSavedChats) {
                    "MAX(COALESCE((SELECT MAX(timestamp) FROM messages WHERE chat_jid = c.chat_jid), 0), COALESCE((SELECT last_timestamp FROM saved_chats WHERE chat_jid = c.chat_jid), 0))"
                } else {
                    "COALESCE((SELECT MAX(timestamp) FROM messages WHERE chat_jid = c.chat_jid), 0)"
                }
                val out = mutableListOf<WaChatSummary>()
                sql.rawQuery(
                    """
                    SELECT
                        c.chat_jid,
                        COALESCE(
                            (SELECT chat_name FROM messages WHERE chat_jid = c.chat_jid AND chat_name != '' AND chat_name NOT LIKE '+%' AND chat_name NOT LIKE '%@%' AND chat_name NOT LIKE 'Grup %' ORDER BY timestamp DESC LIMIT 1),
                            (SELECT chat_name FROM messages WHERE chat_jid = c.chat_jid AND chat_name != '' ORDER BY timestamp DESC LIMIT 1),
                            $savedNameExpr
                            c.chat_jid
                        ),
                        COALESCE((SELECT text FROM messages WHERE chat_jid = c.chat_jid ORDER BY timestamp DESC LIMIT 1), ''),
                        COALESCE((SELECT media_type FROM messages WHERE chat_jid = c.chat_jid ORDER BY timestamp DESC LIMIT 1), ''),
                        $lastTsExpr AS last_ts,
                        COALESCE((SELECT COUNT(*) FROM messages WHERE chat_jid = c.chat_jid), 0) AS total_cnt,
                        COALESCE((SELECT SUM(CASE WHEN is_deleted = 1 THEN 1 ELSE 0 END) FROM messages WHERE chat_jid = c.chat_jid), 0) AS del_cnt,
                        COALESCE((SELECT SUM(CASE WHEN is_view_once = 1 THEN 1 ELSE 0 END) FROM messages WHERE chat_jid = c.chat_jid), 0) AS vo_cnt,
                        $unreadExpr
                    FROM $fromClause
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
                                unreadCount = c.getInt(8),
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
                        val mediaType = c.getString(4) ?: ""
                        val mediaPath = c.getString(6) ?: ""
                        if (mediaType == "image" || mediaType == "video") {
                            if (mediaPath.isBlank()) continue
                            val mf = File(mediaPath)
                            if (!mf.exists() || mf.length() == 0L) continue
                        }
                        out.add(
                            WaStatusItem(
                                id = c.getString(0) ?: "",
                                senderJid = senderJid,
                                senderName = c.getString(2) ?: senderJid,
                                text = c.getString(3) ?: "",
                                mediaType = mediaType,
                                mimeType = c.getString(5) ?: "",
                                mediaPath = mediaPath,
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
            "SELECT * FROM (SELECT id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, COALESCE(quoted_id,''), COALESCE(quoted_sender,''), COALESCE(quoted_text,'') FROM messages WHERE chat_jid = ? ORDER BY timestamp DESC LIMIT 500) sub ORDER BY timestamp ASC",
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

    suspend fun searchMessages(context: Context, query: String, chatJid: String = ""): List<WaMessage> = withContext(Dispatchers.IO) {
        val like = "%$query%"
        if (chatJid.isNotBlank()) {
            queryMessages(
                context,
                "SELECT id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, COALESCE(quoted_id,''), COALESCE(quoted_sender,''), COALESCE(quoted_text,'') FROM messages WHERE chat_jid = ? AND (text LIKE ? OR sender_name LIKE ?) ORDER BY timestamp DESC LIMIT 200",
                arrayOf(chatJid, like, like)
            )
        } else {
            queryMessages(
                context,
                "SELECT id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, COALESCE(quoted_id,''), COALESCE(quoted_sender,''), COALESCE(quoted_text,'') FROM messages WHERE text LIKE ? OR chat_name LIKE ? OR sender_name LIKE ? ORDER BY timestamp DESC LIMIT 200",
                arrayOf(like, like, like)
            )
        }
    }

    suspend fun clearChatMessages(context: Context, chatJid: String) = withContext(Dispatchers.IO) {
        val dbFile = File(File(context.filesDir, "nyx_engine"), "nyx_vault.db")
        if (!dbFile.exists() || dbFile.length() == 0L) return@withContext
        runCatching {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            ).use { db ->
                runCatching {
                    db.rawQuery(
                        "SELECT media_path FROM messages WHERE chat_jid = ? AND media_path != '' AND is_view_once = 0",
                        arrayOf(chatJid)
                    ).use { c ->
                        while (c.moveToNext()) {
                            val mp = c.getString(0)
                            if (!mp.isNullOrBlank()) runCatching { File(mp).delete() }
                        }
                    }
                }
                runCatching {
                    db.execSQL(
                        "DELETE FROM message_reactions WHERE message_id IN (SELECT id FROM messages WHERE chat_jid = ?)",
                        arrayOf(chatJid)
                    )
                }
                db.delete("messages", "chat_jid = ?", arrayOf(chatJid))
            }
        }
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
                val hasReactions = runCatching {
                    sql.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name='message_reactions'",
                        null
                    ).use { it.moveToFirst() }
                }.getOrDefault(false)
                val finalQuery = if (hasReactions && sqlQuery.contains("FROM messages")) {
                    sqlQuery.replaceFirst(
                        "FROM messages",
                        ", COALESCE((SELECT GROUP_CONCAT(emoji, '|') FROM message_reactions WHERE message_id = messages.id), '') FROM messages"
                    )
                } else sqlQuery
                val out = mutableListOf<WaMessage>()
                sql.rawQuery(finalQuery, args).use { c ->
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
                                quotedText = if (c.columnCount > 16) c.getString(16) ?: "" else "",
                                reactions = if (c.columnCount > 17) c.getString(17) ?: "" else ""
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

    private fun snapshotAllChatsBeforeCleanup(sql: SQLiteDatabase) {
        runCatching {
            sql.execSQL(
                """
                CREATE TABLE IF NOT EXISTS saved_chats (
                    chat_jid TEXT PRIMARY KEY,
                    chat_name TEXT NOT NULL DEFAULT '',
                    last_timestamp INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            sql.execSQL(
                """
                INSERT INTO saved_chats (chat_jid, chat_name, last_timestamp)
                SELECT
                    m.chat_jid,
                    COALESCE(
                        (SELECT chat_name FROM messages WHERE chat_jid = m.chat_jid AND chat_name != '' AND chat_name NOT LIKE '+%' AND chat_name NOT LIKE '%@%' ORDER BY timestamp DESC LIMIT 1),
                        (SELECT chat_name FROM messages WHERE chat_jid = m.chat_jid AND chat_name != '' ORDER BY timestamp DESC LIMIT 1),
                        m.chat_jid
                    ),
                    MAX(m.timestamp)
                FROM messages m
                GROUP BY m.chat_jid
                ON CONFLICT(chat_jid) DO UPDATE SET
                    chat_name = CASE WHEN excluded.chat_name != '' AND excluded.chat_name NOT LIKE '+%' AND excluded.chat_name NOT LIKE '%@%' THEN excluded.chat_name WHEN saved_chats.chat_name = '' THEN excluded.chat_name ELSE saved_chats.chat_name END,
                    last_timestamp = MAX(saved_chats.last_timestamp, excluded.last_timestamp)
                """.trimIndent()
            )
        }
    }

    suspend fun deleteMessage(context: Context, msgId: String, mediaPath: String) = withContext(Dispatchers.IO) {
        if (mediaPath.isNotBlank()) {
            runCatching { File(mediaPath).delete() }
        }
        val db = openReadWrite(context) ?: return@withContext
        db.use { sql ->
            runCatching {
                snapshotAllChatsBeforeCleanup(sql)
                sql.delete("messages", "id = ?", arrayOf(msgId))
                runCatching { sql.delete("message_reactions", "message_id = ?", arrayOf(msgId)) }
            }
        }
        runCatching { NyxAutoVault.autoSyncToExternal(context) }
    }

    suspend fun clearDeletedHistory(context: Context) = withContext(Dispatchers.IO) {
        val db = openReadWrite(context) ?: return@withContext
        db.use { sql ->
            runCatching {
                snapshotAllChatsBeforeCleanup(sql)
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
                snapshotAllChatsBeforeCleanup(sql)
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
                snapshotAllChatsBeforeCleanup(sql)
                items.forEach { (id, _) ->
                    sql.delete("messages", "id = ?", arrayOf(id))
                    runCatching { sql.delete("message_reactions", "message_id = ?", arrayOf(id)) }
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
                runCatching {
                    sql.execSQL(
                        "DELETE FROM message_reactions WHERE message_id IN (SELECT id FROM messages WHERE chat_jid = ?)",
                        arrayOf<Any>(chatJid)
                    )
                }
                sql.delete("messages", "chat_jid = ?", arrayOf(chatJid))
                runCatching { sql.delete("saved_chats", "chat_jid = ?", arrayOf(chatJid)) }
                runCatching { sql.delete("chat_read_state", "chat_jid = ?", arrayOf(chatJid)) }
            }
        }
        runCatching { NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true) }
    }

    suspend fun markChatRead(context: Context, chatJid: String, timestamp: Long) = withContext(Dispatchers.IO) {
        val db = openReadWrite(context) ?: return@withContext
        val ts = if (timestamp > 0L) timestamp else System.currentTimeMillis()
        db.use { sql ->
            runCatching {
                sql.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_read_state (
                        chat_jid TEXT PRIMARY KEY,
                        last_read_ts INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                sql.execSQL(
                    """
                    INSERT INTO chat_read_state (chat_jid, last_read_ts)
                    VALUES (?, ?)
                    ON CONFLICT(chat_jid) DO UPDATE SET last_read_ts = MAX(chat_read_state.last_read_ts, excluded.last_read_ts)
                    """.trimIndent(),
                    arrayOf<Any>(chatJid, ts)
                )
            }
        }
    }

    suspend fun clearAllHistory(context: Context) = withContext(Dispatchers.IO) {
        val db = openReadWrite(context)
        if (db != null) {
            db.use { sql ->
                runCatching { sql.execSQL("DELETE FROM messages") }
                runCatching { sql.execSQL("DELETE FROM statuses") }
                runCatching { sql.execSQL("DELETE FROM chat_read_state") }
                runCatching { sql.execSQL("DELETE FROM saved_chats") }
                runCatching { sql.execSQL("DELETE FROM message_reactions") }
            }
        }
        val engineDir = File(context.filesDir, "nyx_engine")
        listOf("media", "rvo_vault", "status_media", "avatars").forEach { sub ->
            runCatching {
                File(engineDir, sub).listFiles()?.forEach { f ->
                    if (f.isFile) f.delete()
                }
            }
        }
    }
}
