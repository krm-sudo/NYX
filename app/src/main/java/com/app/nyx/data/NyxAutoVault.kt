package com.app.nyx.data

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reliable Automatic Persistent Vault in /Documents/NYX/ that survives uninstall or app reset:
 * - Row-count guarded restore: checks real SELECT COUNT(*) FROM messages instead of file size.
 * - Anti-overwrite guard: NEVER overwrites a non-empty external backup with an empty 0-message DB.
 * - Gallery-invisible storage (FRAMR Trash style): writes .nomedia AND stores external backup media
 *   with a .nyxbin suffix so Android Gallery, Google Photos, and FRAMR NEVER index Nyx avatars,
 *   chat photos/videos, stickers, statuses, or View-Once files until the user explicitly clicks Save.
 */
object NyxAutoVault {

    private val SYNC_DIRS = listOf("avatars", "rvo_vault", "media")
    private val DB_FILES = listOf("nyx_vault.db", "nyx_vault.db-wal", "nyx_vault.db-shm")
    private const val VAULT_SUFFIX = ".nyxbin"
    private val syncMutex = Mutex()

    @Volatile
    var startupRestoreDone: Boolean = false

    @Volatile
    private var lastSyncedStamp: String = ""

    @Volatile
    private var legacyMigrationDone: Boolean = false

    fun hasStorageAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun openStorageAccessSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            }.onFailure {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        }
    }

    private fun externalVaultDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "NYX")

    private fun internalEngineDir(context: Context): File =
        File(context.filesDir, "nyx_engine").apply { mkdirs() }

    private fun ensureNoMedia(dir: File) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val nomedia = File(dir, ".nomedia")
            if (!nomedia.exists()) nomedia.createNewFile()
        }
    }

    /**
     * Purges any previously-leaked MediaStore entries under Documents/NYX/ so albums like
     * "avatars" and "rvo_vault" disappear immediately from Gallery & FRAMR.
     */
    private fun purgeLeakedMediaStore(context: Context, extRoot: File) {
        runCatching {
            val prefix = extRoot.absolutePath.trimEnd('/') + "/%"
            val cr = context.contentResolver
            val selection = "${MediaStore.MediaColumns.DATA} LIKE ?"
            val args = arrayOf(prefix)
            cr.delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, selection, args)
            cr.delete(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, selection, args)
            cr.delete(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, selection, args)
        }
    }

    private fun countMessagesInDb(dbFile: File): Int {
        if (!dbFile.exists() || dbFile.length() == 0L) return 0
        return runCatching {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            ).use { sql ->
                val msgCount = runCatching {
                    sql.rawQuery("SELECT COUNT(*) FROM messages", null).use { c ->
                        if (c.moveToFirst()) c.getInt(0) else 0
                    }
                }.getOrDefault(0)
                val statusCount = runCatching {
                    sql.rawQuery("SELECT COUNT(*) FROM statuses", null).use { c ->
                        if (c.moveToFirst()) c.getInt(0) else 0
                    }
                }.getOrDefault(0)
                msgCount + statusCount
            }
        }.getOrDefault(0)
    }

    private val MERGE_TABLES = listOf(
        "messages",
        "statuses",
        "chat_read_state",
        "saved_chats",
        "message_reactions"
    )

    private fun getTableColumns(db: SQLiteDatabase, schema: String, table: String): List<String> {
        return runCatching {
            val cols = mutableListOf<String>()
            db.rawQuery("PRAGMA $schema.table_info($table)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (nameIdx >= 0) {
                        val name = c.getString(nameIdx)
                        if (!name.isNullOrBlank()) cols.add(name)
                    }
                }
            }
            cols
        }.getOrDefault(emptyList())
    }

    /**
     * Safely merges missing rows from external /Documents/NYX/nyx_vault.db into internal DB
     * using SQLite ATTACH + INSERT OR IGNORE on intersecting columns (migration-safe).
     */
    private fun mergeExternalDbIntoInternal(intDb: File, extDb: File): Int {
        val beforeCount = countMessagesInDb(intDb)
        return runCatching {
            SQLiteDatabase.openDatabase(
                intDb.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            ).use { db ->
                runCatching { db.rawQuery("PRAGMA busy_timeout = 5000", null).close() }
                val escapedPath = extDb.absolutePath.replace("'", "''")
                db.execSQL("ATTACH DATABASE '$escapedPath' AS ext_vault")
                try {
                    db.beginTransaction()
                    try {
                        MERGE_TABLES.forEach { table ->
                            val mainCols = getTableColumns(db, "main", table)
                            val extCols = getTableColumns(db, "ext_vault", table).toHashSet()
                            val commonCols = mainCols.filter { it in extCols }
                            if (commonCols.isNotEmpty()) {
                                val colList = commonCols.joinToString(", ") { "`$it`" }
                                db.execSQL(
                                    "INSERT OR IGNORE INTO main.$table ($colList) SELECT $colList FROM ext_vault.$table"
                                )
                            }
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                } finally {
                    runCatching { db.execSQL("DETACH DATABASE ext_vault") }
                }
            }
            val afterCount = countMessagesInDb(intDb)
            (afterCount - beforeCount).coerceAtLeast(0)
        }.getOrDefault(0)
    }

    private fun restoreMissingMedia(extRoot: File, intRoot: File): Boolean {
        var copiedAny = false
        SYNC_DIRS.forEach { dirName ->
            val srcDir = File(extRoot, dirName)
            val dstDir = File(intRoot, dirName).apply { mkdirs() }
            if (srcDir.exists() && srcDir.isDirectory) {
                srcDir.listFiles()?.forEach { f ->
                    if (f.isFile && f.name != ".nomedia") {
                        val restoredName = f.name.removeSuffix(VAULT_SUFFIX)
                        val target = File(dstDir, restoredName)
                        if (!target.exists() || target.length() == 0L) {
                            runCatching {
                                f.copyTo(target, overwrite = true)
                                copiedAny = true
                            }
                        }
                    }
                }
            }
        }
        return copiedAny
    }

    /**
     * Automatically restores chats + photos + View-Once + avatars + statuses from /Documents/NYX/:
     * - Full copy if internal DB has 0 messages (fresh install / reset).
     * - Safe SQLite ATTACH + INSERT OR IGNORE merge if internal DB already has newer messages.
     */
    suspend fun autoRestoreIfNeeded(
        context: Context,
        forceMerge: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        if (!hasStorageAccess(context)) return@withContext false
        if (!forceMerge && startupRestoreDone) return@withContext false
        syncMutex.withLock {
            runCatching {
                lastSyncedStamp = ""
                val extRoot = externalVaultDir()
                if (extRoot.exists()) {
                    ensureNoMedia(extRoot)
                }
                val extDb = File(extRoot, "nyx_vault.db")
                val extCount = countMessagesInDb(extDb)
                if (extCount <= 0) {
                    startupRestoreDone = true
                    return@withLock false
                }

                val intRoot = internalEngineDir(context)
                val intDb = File(intRoot, "nyx_vault.db")
                val intCount = countMessagesInDb(intDb)

                val restored = if (intCount == 0) {
                    File(intRoot, "nyx_vault.db-wal").delete()
                    File(intRoot, "nyx_vault.db-shm").delete()
                    DB_FILES.forEach { name ->
                        val src = File(extRoot, name)
                        if (src.exists() && src.isFile) {
                            src.copyTo(File(intRoot, name), overwrite = true)
                        }
                    }
                    restoreMissingMedia(extRoot, intRoot)
                    true
                } else {
                    val insertedRows = mergeExternalDbIntoInternal(intDb, extDb)
                    val copiedMedia = restoreMissingMedia(extRoot, intRoot)
                    insertedRows > 0 || copiedMedia
                }
                startupRestoreDone = true
                restored
            }.getOrDefault(false)
        }
    }

    /**
     * Incrementally mirrors internal nyx_vault.db + avatars/rvo_vault/media/status_media to /Documents/NYX/
     * using .nomedia + .nyxbin obfuscation so no Gallery app can ever index vault files.
     */
    suspend fun autoSyncToExternal(
        context: Context,
        forceAllowEmpty: Boolean = false,
        pruneDeletedMedia: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        if (!hasStorageAccess(context)) return@withContext false
        syncMutex.withLock {
            runCatching {
                val intRoot = internalEngineDir(context)
                val intDb = File(intRoot, "nyx_vault.db")
                if (!intDb.exists() || intDb.length() == 0L) return@withLock false

                val walFile = File(intRoot, "nyx_vault.db-wal")
                val currentStamp = buildString {
                    append(intDb.length()).append(':').append(intDb.lastModified()).append('|')
                    append(walFile.length()).append(':').append(walFile.lastModified()).append('|')
                    SYNC_DIRS.forEach { d ->
                        val dir = File(intRoot, d)
                        append(dir.lastModified()).append(',')
                    }
                }
                if (!forceAllowEmpty && !pruneDeletedMedia && currentStamp == lastSyncedStamp) {
                    return@withLock false
                }

                val extRoot = externalVaultDir().apply { mkdirs() }
                ensureNoMedia(extRoot)
                val extDb = File(extRoot, "nyx_vault.db")

                val intCount = countMessagesInDb(intDb)
                val extCount = countMessagesInDb(extDb)
                if (!forceAllowEmpty && intCount < extCount) {
                    return@withLock false
                }

                val dbChanged = DB_FILES.any { name ->
                    val src = File(intRoot, name)
                    val dst = File(extRoot, name)
                    src.exists() && src.isFile && (
                        !dst.exists() || dst.length() != src.length() || src.lastModified() > dst.lastModified()
                    )
                }
                if (dbChanged || forceAllowEmpty) {
                    DB_FILES.forEach { name ->
                        val src = File(intRoot, name)
                        val dst = File(extRoot, name)
                        if (src.exists() && src.isFile) {
                            src.copyTo(dst, overwrite = true)
                        } else if (name != "nyx_vault.db" && dst.exists()) {
                            dst.delete()
                        }
                    }
                }

                var migratedLegacy = false
                SYNC_DIRS.forEach { dirName ->
                    val srcDir = File(intRoot, dirName)
                    val dstDir = File(extRoot, dirName).apply { mkdirs() }
                    ensureNoMedia(dstDir)

                    // Migrate/remove any legacy plain .jpg/.mp4/.webp files in /Documents/NYX/<dir> once per process
                    if (!legacyMigrationDone) {
                        dstDir.listFiles()?.forEach { existing ->
                            if (existing.isFile && existing.name != ".nomedia" && !existing.name.endsWith(VAULT_SUFFIX)) {
                                val hiddenTarget = File(dstDir, existing.name + VAULT_SUFFIX)
                                if (!hiddenTarget.exists()) {
                                    existing.renameTo(hiddenTarget)
                                } else {
                                    existing.delete()
                                }
                                migratedLegacy = true
                            }
                        }
                    }

                    val liveNames = hashSetOf<String>()
                    if (srcDir.exists() && srcDir.isDirectory) {
                        srcDir.listFiles()?.forEach { f ->
                            if (f.isFile && f.name != ".nomedia") {
                                liveNames.add(f.name + VAULT_SUFFIX)
                                val target = File(dstDir, f.name + VAULT_SUFFIX)
                                if (!target.exists() || target.length() != f.length()) {
                                    f.copyTo(target, overwrite = true)
                                }
                            }
                        }
                    }
                    if (pruneDeletedMedia) {
                        dstDir.listFiles()?.forEach { existing ->
                            if (existing.isFile && existing.name != ".nomedia" && existing.name !in liveNames) {
                                existing.delete()
                            }
                        }
                    }
                }
                legacyMigrationDone = true
                lastSyncedStamp = currentStamp
                if (migratedLegacy) {
                    purgeLeakedMediaStore(context, extRoot)
                }
                true
            }.getOrDefault(false)
        }
    }

    /**
     * Empties all saved backup databases and media inside /Documents/NYX/
     * while keeping Auto-Vault enabled and preserving .nomedia.
     */
    suspend fun clearExternalVault(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!hasStorageAccess(context)) return@withContext false
        syncMutex.withLock {
            runCatching {
                val extRoot = externalVaultDir()
                if (extRoot.exists()) {
                    extRoot.listFiles()?.forEach { child ->
                        if (child.name != ".nomedia") {
                            child.deleteRecursively()
                        }
                    }
                    ensureNoMedia(extRoot)
                    purgeLeakedMediaStore(context, extRoot)
                }
                true
            }.getOrDefault(false)
        }
    }
}
