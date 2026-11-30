package fr.personal.mesbons.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Keeps a private copy of each original voucher PDF so it can always be shown again. */
class PdfStore(context: Context) {
    private val dir = File(context.filesDir, "pdfs").apply { mkdirs() }

    fun save(bytes: ByteArray): String {
        val name = "${UUID.randomUUID()}.pdf"
        File(dir, name).writeBytes(bytes)
        return name
    }

    fun file(name: String): File = File(dir, name)

    /** Brand artwork cropped from the PDF, cached alongside it. */
    fun logoFile(name: String): File = File(dir, "$name.logo.png")

    fun delete(name: String) {
        File(dir, name).delete()
        logoFile(name).delete()
    }
}

class VoucherRepository(
    private val dao: VoucherDao,
    private val pdfStore: PdfStore,
) {
    fun observeAll(): Flow<List<Voucher>> = dao.observeAll()
    fun observe(id: Long): Flow<Voucher?> = dao.observe(id)
    fun observeUsages(id: Long): Flow<List<Usage>> = dao.observeUsages(id)

    suspend fun get(id: Long): Voucher? = dao.get(id)
    suspend fun getAll(): List<Voucher> = dao.getAll()
    suspend fun findByCode(code: String): Voucher? = dao.findByCode(code.trim())

    fun pdfFile(voucher: Voucher): File? = voucher.pdfFileName?.let(pdfStore::file)?.takeIf { it.exists() }

    /** Inserts or updates [voucher]; stores [pdfBytes] as its original document when given. Returns the id. */
    suspend fun save(voucher: Voucher, pdfBytes: ByteArray? = null): Long = withContext(Dispatchers.IO) {
        val withPdf = if (pdfBytes != null) voucher.copy(pdfFileName = pdfStore.save(pdfBytes)) else voucher
        if (withPdf.id == 0L) {
            dao.insert(withPdf)
        } else {
            dao.update(withPdf)
            withPdf.id
        }
    }

    suspend fun delete(voucher: Voucher) = withContext(Dispatchers.IO) {
        dao.delete(voucher)
        voucher.pdfFileName?.let(pdfStore::delete)
    }

    /** Records that [value] was spent (cents or units) and lowers the remaining balance. */
    suspend fun recordUsage(voucherId: Long, value: Long, note: String) {
        val voucher = dao.get(voucherId) ?: return
        dao.applyUsage(voucher, Usage(voucherId = voucherId, value = value, note = note))
    }

    /** Sets the remaining balance to a known value, e.g. after checking it on the brand's website. */
    suspend fun correctBalance(voucherId: Long, newRemaining: Long) {
        val voucher = dao.get(voucherId) ?: return
        val diff = voucher.remainingValue - newRemaining
        if (diff == 0L) return
        dao.applyUsage(voucher, Usage(voucherId = voucherId, value = diff, note = "Balance corrected"))
    }

    suspend fun setMarkedUsed(voucherId: Long, used: Boolean) {
        val voucher = dao.get(voucherId) ?: return
        dao.update(voucher.copy(markedUsed = used))
    }

    suspend fun setLastReminder(voucherId: Long, days: Int) {
        val voucher = dao.get(voucherId) ?: return
        dao.update(voucher.copy(lastReminderDays = days))
    }
}
