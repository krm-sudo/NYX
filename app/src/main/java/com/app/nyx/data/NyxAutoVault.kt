package com.app.nyx.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Automatic persistent vault in /Documents/NYX/ that survives app uninstall or reset.
 * - Auto-Restore on startup: if internal nyx_vault.db is missing/empty and /Documents/NYX/nyx_vault.db
 *   exists, automatically restores chats, photos, View-Once media, and avatars before engine boots.
 * - Auto-Sync in background: incrementally mirrors new/updated DB & media files to /Documents/NYX/.
 */
object NyxAutoVault {

    private val SYNC_DIRS = listOf("media", "rvo_vault", "avatars")
    private val DB_FILES = listOf("nyx_vault.db", "nyx_vault.db-wal", "nyx_vault.db-shm")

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

    /**
     * Automatically restores chats + photos + View-Once + avatars from /Documents/NYX/
     * when the app was reinstalled or reset (internal DB empty/absent).
     * Returns true if a restore occurred.
     */
    suspend fun autoRestoreIfNeeded(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!hasStorageAccess(context)) return@withContext false
        runCatching {
            val extRoot = externalVaultDir()
            val extDb = File(extRoot, "nyx_vault.db")
            if (!extDb.exists() || extDb.length() <= 4096L) return@withContext false

            val intRoot = internalEngineDir(context)
            val intDb = File(intRoot, "nyx_vault.db")
            // Only auto-restore when internal DB is missing or essentially empty (fresh install/reset)
            if (intDb.exists() && intDb.length() > 16_384L) return@withContext false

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

    /**
     * Incrementally mirrors internal nyx_vault.db + media/rvo_vault/avatars to /Documents/NYX/.
     * Only copies files that are new or changed (fast, zero battery drain).
     */
    suspend fun autoSyncToExternal(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!hasStorageAccess(context)) return@withContext false
        runCatching {
            val intRoot = internalEngineDir(context)
            val intDb = File(intRoot, "nyx_vault.db")
            if (!intDb.exists() || intDb.length() <= 4096L) return@withContext false

            val extRoot = externalVaultDir().apply { mkdirs() }

            DB_FILES.forEach { name ->
                val src = File(intRoot, name)
                val dst = File(extRoot, name)
                if (src.exists() && src.isFile) {
                    if (!dst.exists() || dst.length() != src.length() || dst.lastModified() < src.lastModified()) {
                        src.copyTo(dst, overwrite = true)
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
