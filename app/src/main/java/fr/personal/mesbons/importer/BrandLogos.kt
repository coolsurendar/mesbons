package fr.personal.mesbons.importer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.tom_roush.pdfbox.contentstream.PDFStreamEngine
import com.tom_roush.pdfbox.contentstream.operator.DrawObject
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.state.Concatenate
import com.tom_roush.pdfbox.contentstream.operator.state.Restore
import com.tom_roush.pdfbox.contentstream.operator.state.Save
import com.tom_roush.pdfbox.contentstream.operator.state.SetGraphicsStateParameters
import com.tom_roush.pdfbox.contentstream.operator.state.SetMatrix
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import fr.personal.mesbons.data.PdfStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Provides the brand artwork of a voucher, cropped from its original PDF and cached as a PNG next to it.
 *
 * The images in these PDFs are JPEG 2000 with transparency, which Android can't decode, so instead of extracting
 * them we locate where they are drawn and crop that area from the rendered page.
 */
class BrandLogos(private val pdfStore: PdfStore, private val importer: PdfVoucherImporter) {
    private val cache = LruCache<String, Bitmap>(48)
    private val noLogo = mutableSetOf<String>()
    private val mutex = Mutex()

    suspend fun load(pdfFileName: String?): Bitmap? {
        val name = pdfFileName ?: return null
        cache.get(name)?.let { return it }
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                cache.get(name) ?: if (name in noLogo) null else loadOrExtract(name)
            }
        }
    }

    private fun loadOrExtract(name: String): Bitmap? {
        val logoFile = pdfStore.logoFile(name)
        val bitmap = if (logoFile.exists()) {
            BitmapFactory.decodeFile(logoFile.path)
        } else {
            val pdf = pdfStore.file(name).takeIf { it.exists() } ?: return null
            runCatching { extract(pdf) }.getOrNull()?.also { logo ->
                logoFile.outputStream().use { logo.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        if (bitmap == null) noLogo += name else cache.put(name, bitmap)
        return bitmap
    }

    private fun extract(pdf: File): Bitmap? {
        val (box, pageWidth, pageHeight) = PDDocument.load(pdf).use { doc ->
            val page = doc.getPage(0)
            val locator = ImageLocator().apply { processPage(page) }
            val best = locator.boxes
                .filter { it.width > 40 && it.height > 30 && it.width / it.height < 3f && it.height / it.width < 3f }
                .maxByOrNull { it.width * it.height } ?: return null
            Triple(best, page.mediaBox.width, page.mediaBox.height)
        }
        val page = importer.renderFirstPage(pdf, RENDER_WIDTH)
        val scale = page.width / pageWidth
        val left = (box.x * scale).toInt().coerceIn(0, page.width - 1)
        val top = ((pageHeight - box.y - box.height) * scale).toInt().coerceIn(0, page.height - 1)
        val width = (box.width * scale).toInt().coerceAtMost(page.width - left)
        val height = (box.height * scale).toInt().coerceAtMost(page.height - top)
        if (width < 10 || height < 10) return null
        val crop = Bitmap.createBitmap(page, left, top, width, height)
        val factor = MAX_LOGO_SIZE.toFloat() / maxOf(width, height)
        return if (factor < 1f) {
            Bitmap.createScaledBitmap(crop, (width * factor).toInt(), (height * factor).toInt(), true)
        } else {
            crop
        }
    }

    private data class Box(val x: Float, val y: Float, val width: Float, val height: Float)

    /** Walks the page content and records the placement (in PDF points) of every image, without decoding it. */
    private class ImageLocator : PDFStreamEngine() {
        val boxes = mutableListOf<Box>()

        init {
            addOperator(Concatenate())
            addOperator(DrawObject())
            addOperator(SetGraphicsStateParameters())
            addOperator(Save())
            addOperator(Restore())
            addOperator(SetMatrix())
        }

        override fun processOperator(operator: Operator, operands: MutableList<COSBase>) {
            if (operator.name == "Do") {
                val name = operands.firstOrNull() as? COSName
                val xObject = name?.let { runCatching { resources.getXObject(it) }.getOrNull() }
                if (xObject is PDImageXObject) {
                    val m = graphicsState.currentTransformationMatrix
                    val w = abs(m.scalingFactorX)
                    val h = abs(m.scalingFactorY)
                    boxes += Box(minOf(m.translateX, m.translateX + m.scalingFactorX), minOf(m.translateY, m.translateY + m.scalingFactorY), w, h)
                }
            }
            super.processOperator(operator, operands)
        }
    }

    private companion object {
        const val RENDER_WIDTH = 1400
        const val MAX_LOGO_SIZE = 480
    }
}
