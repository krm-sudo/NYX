package com.app.nyx.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local SQLite vault for Android Notification Listener entries (OTP extractor + non-WA apps).
 */
class NyxLocalStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

    init {
        refreshInMemory()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notif_vault (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                package_name TEXT NOT NULL,
                app_label TEXT NOT NULL,
                title TEXT NOT NULL,
                text TEXT NOT NULL,
                otp_code TEXT NOT NULL DEFAULT '',
                is_chat_app INTEGER NOT NULL DEFAULT 0,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_notif_ts ON notif_vault(timestamp DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    @Synchronized
    fun insertNotification(
        packageName: String,
        appLabel: String,
        title: String,
        text: String,
        otpCode: String,
        isChatApp: Boolean,
        timestamp: Long
    ) {
        val db = writableDatabase
        // Deduplicate rapid identical notifications within 3 seconds
        db.rawQuery(
            """
            SELECT id FROM notif_vault
            WHERE package_name = ? AND title = ? AND text = ? AND timestamp >= ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(packageName, title, text, (timestamp - 3_000L).toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) return
        }

        val values = ContentValues().apply {
            put("package_name", packageName)
            put("app_label", appLabel)
            put("title", title)
            put("text", text)
            put("otp_code", otpCode)
            put("is_chat_app", if (isChatApp) 1 else 0)
            put("timestamp", timestamp)
        }
        db.insert("notif_vault", null, values)

        // Keep vault bounded at 1,500 most recent entries
        db.execSQL(
            """
            DELETE FROM notif_vault
            WHERE id NOT IN (SELECT id FROM notif_vault ORDER BY timestamp DESC LIMIT 1500)
            """.trimIndent()
        )
        refreshInMemory()
    }

    @Synchronized
    fun searchNotifications(query: String): List<CapturedNotification> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return _notifications.value
        val like = "%$trimmed%"
        val result = mutableListOf<CapturedNotification>()
        readableDatabase.rawQuery(
            """
            SELECT id, package_name, app_label, title, text, otp_code, is_chat_app, timestamp
            FROM notif_vault
            WHERE title LIKE ? OR text LIKE ? OR app_label LIKE ? OR otp_code LIKE ?
            ORDER BY timestamp DESC
            LIMIT 120
            """.trimIndent(),
            arrayOf(like, like, like, like)
        ).use { c ->
            while (c.moveToNext()) {
                result += CapturedNotification(
                    id = c.getLong(0),
                    packageName = c.getString(1),
                    appLabel = c.getString(2),
                    title = c.getString(3),
                    text = c.getString(4),
                    otpCode = c.getString(5),
                    isChatApp = c.getInt(6) == 1,
                    timestamp = c.getLong(7)
                )
            }
        }
        return result
    }

    @Synchronized
    fun clearAll() {
        writableDatabase.delete("notif_vault", null, null)
        _notifications.value = emptyList()
    }

    @Synchronized
    fun refreshInMemory() {
        val list = mutableListOf<CapturedNotification>()
        readableDatabase.rawQuery(
            """
            SELECT id, package_name, app_label, title, text, otp_code, is_chat_app, timestamp
            FROM notif_vault
            ORDER BY timestamp DESC
            LIMIT 400
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += CapturedNotification(
                    id = c.getLong(0),
                    packageName = c.getString(1),
                    appLabel = c.getString(2),
                    title = c.getString(3),
                    text = c.getString(4),
                    otpCode = c.getString(5),
                    isChatApp = c.getInt(6) == 1,
                    timestamp = c.getLong(7)
                )
            }
        }
        _notifications.value = list
    }

    companion object {
        private const val DB_NAME = "nyx_notif_vault.db"
        private const val DB_VERSION = 1

        @Volatile
        private var instance: NyxLocalStore? = null

        fun getInstance(context: Context): NyxLocalStore {
            return instance ?: synchronized(this) {
                instance ?: NyxLocalStore(context).also { instance = it }
            }
        }
    }
}
