package fr.personal.mesbons.ui.receipts

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import fr.personal.mesbons.MesBonsApp
import fr.personal.mesbons.data.Receipt
import fr.personal.mesbons.data.ReceiptFiles
import fr.personal.mesbons.data.WarrantyStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.Period

/** Small decoded copies of receipt photos for lists, cached in memory. */
class Thumbnails(private val files: ReceiptFiles) {
    private val cache = LruCache<String, Bitmap>(64)

    suspend fun load(name: String, maxEdge: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$name@$maxEdge"
        cache.get(key) ?: run {
            val file = files.file(name)
            if (!file.exists()) return@run null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?.also { cache.put(key, it) }
        }
    }
}

@Composable
fun ReceiptThumbnail(receipt: Receipt, size: Dp, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as MesBonsApp
    val first = receipt.imageFiles.firstOrNull()
    val bitmap by produceState<Bitmap?>(null, first) {
        value = first?.let { app.container.thumbnails.load(it, 256) }
    }
    val shape = RoundedCornerShape(size * 0.24f)
    Box(
        modifier = modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                current.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.size(size),
            )
        } else {
            Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val Green = Color(0xFF2E7D32)
private val Orange = Color(0xFFE65100)
private val Grey = Color(0xFF757575)

fun warrantyColor(receipt: Receipt, today: LocalDate = LocalDate.now()): Color = when (receipt.warrantyStatus(today)) {
    WarrantyStatus.UNDER_WARRANTY -> Green
    WarrantyStatus.ENDING_SOON -> Orange
    WarrantyStatus.EXPIRED, WarrantyStatus.NONE -> Grey
}

/** "1 yr 4 mo left", "20 days left", "Ended", "No warranty". */
fun warrantyText(receipt: Receipt, today: LocalDate = LocalDate.now()): String {
    val end = receipt.warrantyEnd ?: return "No warranty"
    val days = receipt.warrantyDaysLeft(today) ?: return "No warranty"
    return when {
        days < 0 -> "Warranty ended"
        days == 0L -> "Warranty ends today"
        days <= 45 -> "$days days left"
        else -> {
            val p = Period.between(today, end)
            listOfNotNull(
                p.years.takeIf { it > 0 }?.let { "$it yr" },
                p.months.takeIf { it > 0 }?.let { "$it mo" },
            ).joinToString(" ").ifEmpty { "${p.days} days" } + " left"
        }
    }
}

@Composable
fun WarrantyBadge(receipt: Receipt, modifier: Modifier = Modifier) {
    val color = warrantyColor(receipt)
    Text(
        text = warrantyText(receipt),
        color = color,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Fraction of the warranty period still remaining, for progress bars. */
fun warrantyProgress(receipt: Receipt, today: LocalDate = LocalDate.now()): Float? {
    val end = receipt.warrantyEnd ?: return null
    val total = end.toEpochDay() - receipt.purchaseDate.toEpochDay()
    if (total <= 0) return null
    return ((end.toEpochDay() - today.toEpochDay()).toFloat() / total).coerceIn(0f, 1f)
}

/**
 * Shares the receipt as a PDF: the original one when there is one, otherwise a PDF built from the photos.
 * This is what a store's after-sales service usually asks for.
 */
suspend fun shareReceipt(context: Context, receipt: Receipt, files: ReceiptFiles) {
    val pdf = withContext(Dispatchers.IO) {
        receipt.pdfFileName?.let(files::file)?.takeIf { it.exists() } ?: buildPdf(context, receipt, files)
    } ?: return
    val shared = File(context.cacheDir, "shared").apply { mkdirs() }
    val named = File(shared, "${receipt.title().replace(Regex("[^\\w -]"), "").trim().ifEmpty { "receipt" }}.pdf")
    withContext(Dispatchers.IO) { pdf.copyTo(named, overwrite = true) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", named)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, "Receipt – ${receipt.title()}")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share receipt"))
}

private fun buildPdf(context: Context, receipt: Receipt, files: ReceiptFiles): File? {
    if (receipt.imageFiles.isEmpty()) return null
    val document = PdfDocument()
    receipt.imageFiles.forEachIndexed { index, name ->
        val bitmap = BitmapFactory.decodeFile(files.file(name).path) ?: return@forEachIndexed
        // Page size in points (1/72 in), scaled so a 2400 px photo prints at about A4 height.
        val scale = PAGE_HEIGHT / maxOf(bitmap.width, bitmap.height).toFloat()
        val info = PdfDocument.PageInfo.Builder((bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), index + 1).create()
        val page = document.startPage(info)
        page.canvas.scale(scale, scale)
        page.canvas.drawBitmap(bitmap, 0f, 0f, null)
        document.finishPage(page)
    }
    val out = File(context.cacheDir, "receipt-${receipt.id}.pdf")
    out.outputStream().use(document::writeTo)
    document.close()
    return out
}

private const val PAGE_HEIGHT = 842f
