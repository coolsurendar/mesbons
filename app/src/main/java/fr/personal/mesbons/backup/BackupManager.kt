package fr.personal.mesbons.backup

import android.content.Context
import android.net.Uri
import fr.personal.mesbons.data.AppDatabase
import fr.personal.mesbons.data.ReceiptFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Saves everything (database, voucher PDFs, receipt photos) into one zip the user stores where they like
 * (Google Drive, Files...), and restores it on a new or reset phone.
 */
class BackupManager(private val context: Context, private val database: AppDatabase) {

    /** Folders under filesDir that hold user data. */
    private val dataDirs = listOf("pdfs", ReceiptFiles.DIR)

    suspend fun export(target: Uri) = withContext(Dispatchers.IO) {
        // Flush the write-ahead log so the main database file is complete on its own.
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val output = context.contentResolver.openOutputStream(target) ?: throw IOException("Cannot write the backup")
        ZipOutputStream(output.buffered()).use { zip ->
            zip.addFile(DB_ENTRY, context.getDatabasePath(AppDatabase.NAME))
            dataDirs.forEach { dir ->
                File(context.filesDir, dir).listFiles()?.filter { it.isFile }?.forEach { zip.addFile("$dir/${it.name}", it) }
            }
        }
    }

    /**
     * Replaces all current data with the backup. The database is closed, so the app must be restarted afterwards.
     * @throws IOException if the file is not a Mes Bons backup (nothing is changed in that case).
     */
    suspend fun restore(source: Uri) = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        extractTo(source, staging)
        if (!File(staging, DB_ENTRY).exists()) {
            staging.deleteRecursively()
            throw IOException("This file is not a Mes Bons backup")
        }
        database.close()
        val dbFile = context.getDatabasePath(AppDatabase.NAME)
        listOf("", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
        File(staging, DB_ENTRY).copyTo(dbFile, overwrite = true)
        dataDirs.forEach { dir ->
            val target = File(context.filesDir, dir).apply { deleteRecursively(); mkdirs() }
            File(staging, dir).listFiles()?.forEach { it.copyTo(File(target, it.name), overwrite = true) }
        }
        staging.deleteRecursively()
    }

    private fun extractTo(source: Uri, staging: File) {
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("Cannot read the backup")
        ZipInputStream(input.buffered()).use { zip ->
            generateSequence { zip.nextEntry }.filter { !it.isDirectory }.forEach { entry ->
                val out = File(staging, entry.name)
                // Ignore anything that would land outside the staging folder ("zip slip").
                if (!out.canonicalPath.startsWith(staging.canonicalPath + File.separator)) return@forEach
                out.parentFile?.mkdirs()
                out.outputStream().use { zip.copyTo(it) }
            }
        }
    }

    private fun ZipOutputStream.addFile(name: String, file: File) {
        if (!file.exists()) return
        putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(this) }
        closeEntry()
    }

    private companion object {
        const val DB_ENTRY = "database/mes-bons.db"
    }
}
