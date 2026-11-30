package fr.personal.mesbons.importer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.text.PDFTextStripper
import fr.personal.mesbons.data.CodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class DetectedBarcode(val format: CodeFormat, val value: String)

/** What an import produced: parsed fields, the barcode if one was found, and the original file. */
data class ImportResult(
    val parsed: ParsedVoucher,
    val barcode: DetectedBarcode?,
    val pdfBytes: ByteArray?,
)

class PdfVoucherImporter(private val context: Context) {

    suspend fun readBytes(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read the selected file")
    }

    suspend fun import(uri: Uri): ImportResult = import(readBytes(uri))

    suspend fun import(bytes: ByteArray): ImportResult = withContext(Dispatchers.IO) {
        val (text, links) = PDDocument.load(bytes).use { doc ->
            val links = doc.pages.flatMap { page ->
                page.annotations.filterIsInstance<PDAnnotationLink>()
                    .mapNotNull { (it.action as? PDActionURI)?.uri }
            }
            PDFTextStripper().getText(doc) to links
        }
        ImportResult(
            parsed = VoucherTextParser.parse(text, links),
            barcode = detectBarcode(renderFirstPage(bytes, RENDER_WIDTH)),
            pdfBytes = bytes,
        )
    }

    /** Renders the first page of [pdf] on a white background. Also used to display the original document. */
    fun renderFirstPage(pdf: File, width: Int): Bitmap =
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                renderer.openPage(0).use { page ->
                    val height = width * page.height / page.width
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }

    private fun renderFirstPage(bytes: ByteArray, width: Int): Bitmap {
        val temp = File.createTempFile("import", ".pdf", context.cacheDir)
        return try {
            temp.writeBytes(bytes)
            renderFirstPage(temp, width)
        } finally {
            temp.delete()
        }
    }

    private suspend fun detectBarcode(bitmap: Bitmap): DetectedBarcode? {
        val barcodes = BarcodeScanning.getClient().process(InputImage.fromBitmap(bitmap, 0)).await()
        return barcodes
            .filter { !it.rawValue.isNullOrBlank() && it.format.toCodeFormat() != null }
            .maxByOrNull { (it.boundingBox?.width() ?: 0) * (it.boundingBox?.height() ?: 0) }
            ?.let { DetectedBarcode(it.format.toCodeFormat()!!, it.rawValue!!) }
    }

    private companion object {
        const val RENDER_WIDTH = 1600
    }
}

/** Maps an ML Kit barcode format constant to our [CodeFormat]. */
fun Int.toCodeFormat(): CodeFormat? = when (this) {
    Barcode.FORMAT_QR_CODE -> CodeFormat.QR_CODE
    Barcode.FORMAT_CODE_128 -> CodeFormat.CODE_128
    Barcode.FORMAT_CODE_39 -> CodeFormat.CODE_39
    Barcode.FORMAT_CODE_93 -> CodeFormat.CODE_93
    Barcode.FORMAT_EAN_13 -> CodeFormat.EAN_13
    Barcode.FORMAT_EAN_8 -> CodeFormat.EAN_8
    Barcode.FORMAT_UPC_A -> CodeFormat.UPC_A
    Barcode.FORMAT_ITF -> CodeFormat.ITF
    Barcode.FORMAT_PDF417 -> CodeFormat.PDF_417
    Barcode.FORMAT_DATA_MATRIX -> CodeFormat.DATA_MATRIX
    Barcode.FORMAT_AZTEC -> CodeFormat.AZTEC
    else -> null
}
