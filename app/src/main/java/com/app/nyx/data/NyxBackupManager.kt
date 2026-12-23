package com.app.nyx.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val dbExists: Boolean,
    val mediaCount: Int,
    val totalBytes: Long
) {
    val sizeLabel: String
        get() = when {
            totalBytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", totalBytes / (1024.0 * 1024.0))
            totalBytes >= 1024L -> String.format(Locale.US, "%.0f KB", totalBytes / 1024.0)
            else -> "$totalBytes B"
        }
}

/**
 * Local ZIP backup & restore for NYX chats + media + RVO Vault + avatars.
 * Exported via Android Storage Access Framework (SAF) so the archive lives outside
 * app-private storage and survives app uninstall or reset.
 */
object NyxBackupManager {
    private val BACKUP_DIRS = listOf("media", "rvo_vault", "avatars")
    private val BACKUP_DB_FILES = listOf("nyx_vault.db", "nyx_vault.db-wal", "nyx_vault.db-shm")

    fun engineDir(context: Context): File = File(context.filesDir, "nyx_engine").apply { mkdirs() }

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "nyx-backup-$stamp.zip"
    }

    fun getSummary(context: Context): BackupSummary {
        val root = engineDir(context)
        val dbFile = File(root, "nyx_vault.db")
        var total = 0L
        var mediaCnt = 0
        BACKUP_DB_FILES.forEach { name ->
            val f = File(root, name)
            if (f.exists() && f.isFile) total += f.length()
        }
        BACKUP_DIRS.forEach { dirName ->
            val dir = File(root, dirName)
            if (dir.exists() && dir.isDirectory) {
                dir.walkTopDown().filter { it.isFile }.forEach { f ->
                    total += f.length()
                    if (dirName == "media" || dirName == "rvo_vault") mediaCnt++
                }
            }
        }
        return BackupSummary(
            dbExists = dbFile.exists() && dbFile.length() > 0L,
            mediaCount = mediaCnt,
            totalBytes = total
        )
    }

    suspend fun exportBackupZip(context: Context, destUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = engineDir(context)
            val outStream = context.contentResolver.openOutputStream(destUri)
                ?: error("Tidak bisa membuka lokasi penyimpanan tujuan.")
            var exported = 0
            ZipOutputStream(BufferedOutputStream(outStream)).use { zos ->
                BACKUP_DB_FILES.forEach { name ->
                    val f = File(root, name)
                    if (f.exists() && f.isFile) {
                        addFileToZip(zos, f, name)
                        exported++
                    }
                }
                BACKUP_DIRS.forEach { dirName ->
                    val dir = File(root, dirName)
                    if (dir.exists() && dir.isDirectory) {
                        dir.walkTopDown().filter { it.isFile }.forEach { f ->
                            val rel = "$dirName/" + f.relativeTo(dir).invariantSeparatorsPath
                            addFileToZip(zos, f, rel)
                            exported++
                        }
                    }
                }
            }
            exported
        }
    }

    suspend fun restoreBackupZip(context: Context, srcUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = engineDir(context)
            val rootCanonical = root.canonicalPath + File.separator
            val inStream = context.contentResolver.openInputStream(srcUri)
                ?: error("Tidak bisa membaca file cadangan.")
            File(root, "nyx_vault.db-wal").delete()
            File(root, "nyx_vault.db-shm").delete()
            var restored = 0
            val buf = ByteArray(16 * 1024)
            ZipInputStream(BufferedInputStream(inStream)).use { zis ->
                while (true) {
                    val entry: ZipEntry = zis.nextEntry ?: break
                    if (entry.isDirectory) {
                        zis.closeEntry()
                        continue
                    }
                    val entryName = entry.name.replace('\\', '/').trimStart('/')
                    val allowed = BACKUP_DB_FILES.contains(entryName) ||
                        BACKUP_DIRS.any { entryName.startsWith("$it/") }
                    if (!allowed) {
                        zis.closeEntry()
                        continue
                    }
                    val target = File(root, entryName)
                    if (!target.canonicalPath.startsWith(rootCanonical)) {
                        zis.closeEntry()
                        continue
                    }
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { fos ->
                        while (true) {
                            val read = zis.read(buf)
                            if (read <= 0) break
                            fos.write(buf, 0, read)
                        }
                    }
                    restored++
                    zis.closeEntry()
                }
            }
            if (restored == 0) error("File ZIP tidak berisi cadangan NYX yang valid.")
            restored
        }
    }

    private fun addFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        val entry = ZipEntry(entryName)
        zos.putNextEntry(entry)
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                zos.write(buf, 0, read)
            }
        }
        zos.closeEntry()
    }
}
