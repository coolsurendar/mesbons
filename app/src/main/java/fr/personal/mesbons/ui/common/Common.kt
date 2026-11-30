package fr.personal.mesbons.ui.common

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import fr.personal.mesbons.data.CodeFormat
import fr.personal.mesbons.data.ValueType
import fr.personal.mesbons.data.Voucher
import fr.personal.mesbons.data.VoucherStatus
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private val EURO = NumberFormat.getCurrencyInstance(Locale.FRANCE)

fun formatCents(cents: Long): String = EURO.format(cents / 100.0)

/** "50,00 €" or "1 place de cinéma". */
fun formatValue(voucher: Voucher, value: Long): String = when (voucher.valueType) {
    ValueType.AMOUNT -> formatCents(value)
    ValueType.UNITS -> "$value ${voucher.unitLabel.ifBlank { if (value == 1L) "item" else "items" }}"
}

/** Value typed by the user ("12,50", "12.5", "2") in the voucher's unit, or null if invalid. */
fun parseUserValue(input: String, type: ValueType): Long? {
    val trimmed = input.trim().replace(" ", "")
    if (trimmed.isEmpty()) return null
    return when (type) {
        ValueType.UNITS -> trimmed.toLongOrNull()
        ValueType.AMOUNT -> trimmed.replace(',', '.').toBigDecimalOrNull()?.movePointRight(2)?.toLong()
    }?.takeIf { it >= 0 }
}

/** Inverse of [parseUserValue], for pre-filling text fields. */
fun valueToInput(value: Long, type: ValueType): String = when (type) {
    ValueType.UNITS -> value.toString()
    ValueType.AMOUNT -> "%d,%02d".format(value / 100, value % 100)
}

private val Green = Color(0xFF2E7D32)
private val Orange = Color(0xFFE65100)
private val Red = Color(0xFFC62828)
private val Grey = Color(0xFF757575)

fun expiryColor(voucher: Voucher, today: LocalDate = LocalDate.now()): Color {
    if (voucher.status(today) != VoucherStatus.ACTIVE) return Grey
    val days = voucher.daysLeft(today) ?: return Green
    return when {
        days <= 7 -> Red
        days <= 30 -> Orange
        else -> Green
    }
}

fun expiryText(voucher: Voucher, today: LocalDate = LocalDate.now()): String {
    val days = voucher.daysLeft(today) ?: return "No expiry date"
    return when {
        voucher.status(today) == VoucherStatus.USED -> "Used"
        days < 0 -> "Expired on ${voucher.expiryDate!!.format(DATE_FORMAT)}"
        days == 0L -> "Expires today"
        days == 1L -> "Expires tomorrow"
        else -> "$days days left"
    }
}

/** Short date for display, e.g. "30 Nov 2026". */
val DISPLAY_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

/** Status pill: tinted background with coloured text. [solid] for use on coloured backgrounds. */
@Composable
fun ExpiryBadge(voucher: Voucher, modifier: Modifier = Modifier, solid: Boolean = false) {
    val color = expiryColor(voucher)
    Text(
        text = expiryText(voucher),
        color = if (solid) Color.White else color,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .background(if (solid) color else color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

fun CodeFormat.isSquare(): Boolean =
    this == CodeFormat.QR_CODE || this == CodeFormat.DATA_MATRIX || this == CodeFormat.AZTEC

/** Renders [value] as a barcode bitmap, or null if the value isn't valid for that format. */
fun renderBarcode(value: String, format: CodeFormat, width: Int): Bitmap? = try {
    val height = if (format.isSquare()) width else width / 3
    val matrix = MultiFormatWriter().encode(
        value, BarcodeFormat.valueOf(format.name), width, height, mapOf(EncodeHintType.MARGIN to 1),
    )
    val pixels = IntArray(matrix.width * matrix.height) { i ->
        if (matrix.get(i % matrix.width, i / matrix.width)) AndroidColor.BLACK else AndroidColor.WHITE
    }
    Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
} catch (_: Exception) {
    null
}
