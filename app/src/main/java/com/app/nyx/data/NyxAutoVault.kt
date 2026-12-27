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

    private val SYNC_DIRS = listOf("avatars", "rvo_vault", "media", "status_media")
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

    /**
     * Automatically restores chats + photos + View-Once + avatars + statuses from /Documents/NYX/
     * whenever internal DB has 0 messages while /Documents/NYX/ has saved messages.
     */
    suspend fun autoRestoreIfNeeded(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!hasStorageAccess(context)) return@withContext false
        if (startupRestoreDone) return@withContext false
        startupRestoreDone = true
        syncMutex.withLock {
            runCatching {
                lastSyncedStamp = ""
                val extRoot = externalVaultDir()
                if (extRoot.exists()) {
                    ensureNoMedia(extRoot)
                }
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
                            if (f.isFile && f.name != ".nomedia") {
                                val restoredName = f.name.removeSuffix(VAULT_SUFFIX)
                                val target = File(dstDir, restoredName)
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
                if (!forceAllowEmpty && intCount == 0 && extCount > 0) {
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
