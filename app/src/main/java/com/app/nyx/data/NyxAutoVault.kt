package com.app.nyx.data

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.os.Environment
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
 * - Atomic-safe incremental sync called automatically from NyxEngineService in background whenever
 *   new messages or media arrive, plus on Settings grant and explicit deletes.
 */
object NyxAutoVault {

    private val SYNC_DIRS = listOf("avatars", "rvo_vault", "media", "status_media")
    private val DB_FILES = listOf("nyx_vault.db", "nyx_vault.db-wal", "nyx_vault.db-shm")
    private val syncMutex = Mutex()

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

    private fun countMessagesInDb(dbFile: File): Int {
        if (!dbFile.exists() || dbFile.length() == 0L) return 0
        return runCatching {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            ).use { sql ->
                sql.rawQuery("SELECT COUNT(*) FROM messages", null).use { c ->
                    if (c.moveToFirst()) c.getInt(0) else 0
                }
            }
        }.getOrDefault(0)
    }

    /**
     * Automatically restores chats + photos + View-Once + avatars from /Documents/NYX/
     * whenever internal DB has 0 messages while /Documents/NYX/ has saved messages.
     */
    suspend fun autoRestoreIfNeeded(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!hasStorageAccess(context)) return@withContext false
        syncMutex.withLock {
            runCatching {
                val extRoot = externalVaultDir()
                val extDb = File(extRoot, "nyx_vault.db")
                val extCount = countMessagesInDb(extDb)
                if (extCount <= 0) return@withLock false

                val intRoot = internalEngineDir(context)
                val intDb = File(intRoot, "nyx_vault.db")
                val intCount = countMessagesInDb(intDb)

                // Only auto-restore if internal vault is empty (fresh install / reset)
                if (intCount > 0) return@withLock false

                File(intRoot, "nyx_vault.db-wal").delete()
                File(intRoot, "nyx_vault.db-shm").delete()

                DB_FILES.forEach { name ->
                    val src = File(extRoot, name)
                    if (src.exists() && src.isFile) {
                        src.copyTo(File(intRoot, name), overwrite = true)
                    }
                }
                SYNC_DIRS.forEach { dirName ->
                    val srcDir = File(extRoot, dirName)
                    val dstDir = File(intRoot, dirName).apply { mkdirs() }
                    if (srcDir.exists() && srcDir.isDirectory) {
                        srcDir.listFiles()?.forEach { f ->
                            if (f.isFile) {
                                val target = File(dstDir, f.name)
                                if (!target.exists() || target.length() != f.length()) {
                                    f.copyTo(target, overwrite = true)
                                }
                            }
                        }
                    }
                }
                true
            }.getOrDefault(false)
        }
    }

    /**
     * Incrementally mirrors internal nyx_vault.db + media/rvo_vault/avatars to /Documents/NYX/.
     * Refuses to overwrite a non-empty external backup with a 0-message internal DB unless
     * forceAllowEmpty = true (explicit user "Bersihkan Arsip Chat").
     */
    suspend fun autoSyncToExternal(
        context: Context,
        forceAllowEmpty: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        if (!hasStorageAccess(context)) return@withContext false
        syncMutex.withLock {
            runCatching {
                val intRoot = internalEngineDir(context)
                val intDb = File(intRoot, "nyx_vault.db")
                if (!intDb.exists() || intDb.length() == 0L) return@withLock false

                val extRoot = externalVaultDir().apply { mkdirs() }
                val extDb = File(extRoot, "nyx_vault.db")

                val intCount = countMessagesInDb(intDb)
                val extCount = countMessagesInDb(extDb)
                if (!forceAllowEmpty && intCount == 0 && extCount > 0) {
                    // Safety guard: never clobber valid backup with empty DB!
                    return@withLock false
                }

                // Copy DB + WAL/SHM together when any of them changed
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

                SYNC_DIRS.forEach { dirName ->
                    val srcDir = File(intRoot, dirName)
                    val dstDir = File(extRoot, dirName).apply { mkdirs() }
                    if (srcDir.exists() && srcDir.isDirectory) {
                        srcDir.listFiles()?.forEach { f ->
                            if (f.isFile) {
                                val target = File(dstDir, f.name)
                                if (!target.exists() || target.length() != f.length()) {
                                    f.copyTo(target, overwrite = true)
                                }
                            }
                        }
                    }
                }
                true
            }.getOrDefault(false)
        }
    }
}
