package fr.personal.mesbons.ui.checkout

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.personal.mesbons.data.Voucher
import fr.personal.mesbons.ui.common.formatValue
import fr.personal.mesbons.ui.common.renderBarcode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full-screen code for the cashier: white background, maximum brightness, screen kept on.
 * Tap anywhere to close.
 */
@Composable
fun CheckoutScreen(voucher: Voucher?, pdfFile: File?, renderPdf: (File) -> Bitmap, onClose: () -> Unit) {
    MaxBrightness()
    // The system back gesture closes the same way as a tap, so the "did you use it?" prompt still appears.
    BackHandler(onBack = onClose)
    if (voucher == null) return
    val format = voucher.barcodeFormat
    val image by produceState<Bitmap?>(null, voucher.id) {
        value = withContext(Dispatchers.Default) {
            when {
                format != null && voucher.barcodeValue.isNotBlank() -> renderBarcode(voucher.barcodeValue, format, 1200)
                pdfFile != null -> renderPdf(pdfFile)
                else -> null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .clickable(onClick = onClose)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Text(voucher.brand, color = Color.Black, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(formatValue(voucher, voucher.remainingValue), color = Color.DarkGray, fontSize = 20.sp)
        image?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Barcode",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (voucher.code.isNotBlank()) BigCode("Code", voucher.code)
        if (voucher.pin.isNotBlank()) BigCode("PIN", voucher.pin)
        Text("Tap to close", color = Color.Gray, fontSize = 14.sp)
    }
}

@Composable
private fun BigCode(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.Gray, fontSize = 14.sp)
        Text(value, color = Color.Black, fontSize = 26.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MaxBrightness() {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(activity) {
        val window = activity.window
        val previous = window.attributes.screenBrightness
        window.attributes = window.attributes.apply { screenBrightness = 1f }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window.attributes = window.attributes.apply { screenBrightness = previous }
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
