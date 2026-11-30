package fr.personal.mesbons.importer

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import fr.personal.mesbons.data.ReceiptFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

/** A receipt waiting to be reviewed: its files are already stored, the fields are a best guess. */
data class ReceiptDraft(
    val parsed: ParsedReceipt,
    val imageFiles: List<String>,
    val pdfFileName: String? = null,
)

/** Turns photos, scans and invoice PDFs into [ReceiptDraft]s. Everything runs on the phone. */
class ReceiptImporter(
    private val context: Context,
    private val files: ReceiptFiles,
    private val pdfRenderer: PdfVoucherImporter,
) {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** Photos or scanned pages; [pdfUri] is the scanner's PDF of the same pages, kept for sharing. */
    suspend fun fromImages(uris: List<Uri>, pdfUri: Uri? = null): ReceiptDraft = withContext(Dispatchers.IO) {
        val names = uris.map(files::saveImage)
        val pdfName = pdfUri?.let { uri -> context.contentResolver.openInputStream(uri)?.use { files.savePdf(it.readBytes()) } }
        ReceiptDraft(ReceiptTextParser.parse(recognise(names.firstOrNull())), names, pdfName)
    }

    /** Extra photos added to an existing receipt; returns the stored file names. */
    suspend fun saveImages(uris: List<Uri>): List<String> = withContext(Dispatchers.IO) { uris.map(files::saveImage) }

    /** An invoice PDF: text read directly, first page kept as a picture for the list and detail screens. */
    suspend fun fromPdf(bytes: ByteArray): ReceiptDraft = withContext(Dispatchers.IO) {
        val pdfName = files.savePdf(bytes)
        val text = PDDocument.load(bytes).use { PDFTextStripper().getText(it) }
        val cover = files.saveBitmap(pdfRenderer.renderFirstPage(files.file(pdfName), COVER_WIDTH))
        ReceiptDraft(ReceiptTextParser.parse(text), listOf(cover), pdfName)
    }

    private suspend fun recognise(imageName: String?): String {
        val name = imageName ?: return ""
        return runCatching {
            recognizer.process(InputImage.fromFilePath(context, Uri.fromFile(File(files.dir, name)))).await().text
        }.getOrDefault("")
    }

    private companion object {
        const val COVER_WIDTH = 1400
    }
}
