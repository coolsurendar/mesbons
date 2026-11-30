package fr.personal.mesbons.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Photos and PDFs of receipts, in the app's private storage. */
class ReceiptFiles(private val context: Context) {
    val dir = File(context.filesDir, DIR).apply { mkdirs() }

    fun file(name: String): File = File(dir, name)

    /** Copies an image, downscaled to [MAX_EDGE] px and re-encoded as JPEG (EXIF rotation applied). */
    fun saveImage(uri: Uri): String {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > MAX_EDGE) {
                val scale = MAX_EDGE.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
        }
        return saveBitmap(bitmap)
    }

    fun saveBitmap(bitmap: Bitmap): String {
        val name = "${UUID.randomUUID()}.jpg"
        file(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        return name
    }

    fun savePdf(bytes: ByteArray): String {
        val name = "${UUID.randomUUID()}.pdf"
        file(name).writeBytes(bytes)
        return name
    }

    fun delete(names: Collection<String>) {
        names.forEach { file(it).delete() }
    }

    companion object {
        const val DIR = "receipts"
        private const val MAX_EDGE = 2400
        private const val JPEG_QUALITY = 88
    }
}

private const val ORPHAN_AGE_MS = 6 * 60 * 60 * 1000L

class ReceiptRepository(private val dao: ReceiptDao, val files: ReceiptFiles) {
    fun observeAll(): Flow<List<Receipt>> = dao.observeAll()
    fun observe(id: Long): Flow<Receipt?> = dao.observe(id)

    suspend fun get(id: Long): Receipt? = dao.get(id)
    suspend fun getAll(): List<Receipt> = dao.getAll()

    suspend fun save(receipt: Receipt): Long = withContext(Dispatchers.IO) {
        if (receipt.id == 0L) {
            dao.insert(receipt)
        } else {
            dao.update(receipt)
            receipt.id
        }
    }

    suspend fun delete(receipt: Receipt) = withContext(Dispatchers.IO) {
        dao.delete(receipt)
        files.delete(receipt.imageFiles + listOfNotNull(receipt.pdfFileName))
    }

    /**
     * Deletes stored photos/PDFs no receipt refers to, e.g. from an import abandoned when the app was killed.
     * Only files older than a few hours, so a receipt being edited right now is never touched.
     */
    suspend fun deleteOrphanFiles() = withContext(Dispatchers.IO) {
        val used = dao.getAll().flatMap { it.imageFiles + listOfNotNull(it.pdfFileName) }.toSet()
        val cutoff = System.currentTimeMillis() - ORPHAN_AGE_MS
        files.dir.listFiles()?.filter { it.name !in used && it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        dao.get(id)?.let { dao.update(it.copy(archived = archived)) }
    }

    suspend fun setWarrantyReminder(id: Long, days: Int) {
        dao.get(id)?.let { dao.update(it.copy(lastWarrantyReminderDays = days)) }
    }

    suspend fun setReturnReminder(id: Long, days: Int) {
        dao.get(id)?.let { dao.update(it.copy(lastReturnReminderDays = days)) }
    }
}
