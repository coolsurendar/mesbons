package fr.personal.mesbons.ui.common

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.personal.mesbons.MesBonsApp
import fr.personal.mesbons.data.Voucher
import java.util.Locale
import kotlin.math.abs

/** Brand colours for stores we commonly get vouchers for; matched on a word of the brand name. */
private val KNOWN_BRANDS = listOf(
    "leroy" to Color(0xFF78BE20),
    "pathe" to Color(0xFFF7B500),
    "pathé" to Color(0xFFF7B500),
    "fnac" to Color(0xFFE1A925),
    "darty" to Color(0xFFE30613),
    "decathlon" to Color(0xFF0082C3),
    "carrefour" to Color(0xFF1E5BC6),
    "amazon" to Color(0xFFFF9900),
    "ikea" to Color(0xFF0058A3),
    "sephora" to Color(0xFF111111),
    "zalando" to Color(0xFFFF6900),
    "cultura" to Color(0xFF5C2D91),
    "boulanger" to Color(0xFFE2001A),
    "auchan" to Color(0xFFE2001A),
    "leclerc" to Color(0xFF0066B3),
    "intersport" to Color(0xFF003DA5),
    "ugc" to Color(0xFF1A1A1A),
)

/** Pleasant fallback colours, picked deterministically from the brand name. */
private val FALLBACK = listOf(
    Color(0xFF5B5BD6), Color(0xFF0E9F8E), Color(0xFFD9485F), Color(0xFF3D7BD9),
    Color(0xFF8E4EC6), Color(0xFFE07A1F), Color(0xFF2F855A), Color(0xFFB83280),
)

fun brandColor(brand: String): Color {
    val lower = brand.lowercase(Locale.FRENCH)
    KNOWN_BRANDS.firstOrNull { (key, _) -> key in lower }?.let { return it.second }
    return FALLBACK[Math.floorMod(lower.hashCode(), FALLBACK.size)]
}

/** Black or white, whichever reads better on [background]. */
fun contentColorOn(background: Color): Color = if (background.luminance() > 0.55f) Color(0xFF111111) else Color.White

/** True when the left and right edges of [bitmap] are one flat colour (a logo on a background). */
private fun hasPlainEdge(bitmap: Bitmap): Boolean {
    val reference = bitmap.getPixel(2, bitmap.height / 2)
    return listOf(2, bitmap.width - 3).all { x ->
        (1..9).all { i ->
            val p = bitmap.getPixel(x, bitmap.height * i / 10)
            val diff = maxOf(
                abs(android.graphics.Color.red(p) - android.graphics.Color.red(reference)),
                abs(android.graphics.Color.green(p) - android.graphics.Color.green(reference)),
                abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(reference)),
            )
            diff < 28
        }
    }
}

/** "Leroy Merlin" -> "LM", "Pathe" -> "P". */
fun monogram(brand: String): String =
    brand.split(' ', '-', '|').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
        .ifEmpty { "?" }

/**
 * The voucher's brand artwork, cropped from its PDF; a brand-coloured monogram when there is no PDF.
 * Shown as a rounded tile whose background matches the artwork's own edge colour.
 */
@Composable
fun BrandLogo(voucher: Voucher, size: Dp, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as MesBonsApp
    val logo by produceState<Bitmap?>(null, voucher.pdfFileName) {
        value = app.container.logos.load(voucher.pdfFileName)
    }
    val shape = RoundedCornerShape(size * 0.28f)
    val current = logo
    if (current != null) {
        // A logo on a plain background blends into a tile of that colour; busy card artwork sits on a dark tile.
        val plainEdge = hasPlainEdge(current)
        val edge = Color(current.getPixel(2, current.height / 2))
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(if (plainEdge) edge else Color(0xFF15171C))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = voucher.brand,
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(size * if (plainEdge) 0.06f else 0.04f).clip(RoundedCornerShape(size * 0.08f)),
            )
        }
    } else {
        val color = brandColor(voucher.brand)
        Box(
            modifier = modifier.size(size).clip(shape).background(color),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                monogram(voucher.brand),
                color = contentColorOn(color),
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp,
            )
        }
    }
}
