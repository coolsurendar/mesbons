package fr.personal.mesbons.ui.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.personal.mesbons.data.Usage
import fr.personal.mesbons.data.ValueType
import fr.personal.mesbons.data.Voucher
import fr.personal.mesbons.data.VoucherStatus
import fr.personal.mesbons.ui.common.BrandLogo
import fr.personal.mesbons.ui.common.DISPLAY_DATE
import fr.personal.mesbons.ui.common.ExpiryBadge
import fr.personal.mesbons.ui.common.brandColor
import fr.personal.mesbons.ui.common.contentColorOn
import fr.personal.mesbons.ui.common.formatValue
import fr.personal.mesbons.ui.common.parseUserValue
import fr.personal.mesbons.ui.common.renderBarcode
import fr.personal.mesbons.ui.common.valueToInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Callbacks for everything the detail screen can do, to keep the composable's signature short. */
data class DetailActions(
    val onBack: () -> Unit,
    val onCheckout: () -> Unit,
    val onEdit: () -> Unit,
    val onDelete: () -> Unit,
    val onRecordUse: (value: Long, note: String) -> Unit,
    val onCorrectBalance: (remaining: Long) -> Unit,
    val onSetMarkedUsed: (Boolean) -> Unit,
)

private enum class ValueDialog { NONE, RECORD_USE, AFTER_CHECKOUT, CORRECT_BALANCE, BALANCE_SEEN }

/**
 * @param askUsage true right after the checkout screen was closed: the user is asked what they spent.
 * @param onAskUsageHandled called once that prompt has been shown, so it isn't shown again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherDetailScreen(
    voucher: Voucher?,
    usages: List<Usage>,
    pdfFile: File?,
    renderPdf: (File) -> Bitmap,
    actions: DetailActions,
    askUsage: Boolean = false,
    onAskUsageHandled: () -> Unit = {},
) {
    var dialog by remember { mutableStateOf(ValueDialog.NONE) }
    var confirmDelete by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(askUsage, voucher?.id) {
        if (!askUsage || voucher == null) return@LaunchedEffect
        if (voucher.status() == VoucherStatus.ACTIVE) dialog = ValueDialog.AFTER_CHECKOUT
        onAskUsageHandled()
    }
    // After "Check balance", ask for the balance seen once the user comes back from the browser or the call.
    var awaitingBalance by rememberSaveable { mutableStateOf(false) }
    ReturnFromBrowserEffect(isWaiting = { awaitingBalance }) {
        awaitingBalance = false
        dialog = ValueDialog.BALANCE_SEEN
    }
    val checkBalance: () -> Unit = {
        voucher?.let { v ->
            if (v.code.isNotBlank()) {
                copyToClipboard(context, "Code", v.code)
                val pinHint = if (v.pin.isNotBlank()) " PIN: ${v.pin}" else ""
                val where = if (v.balanceUrl.startsWith("tel:")) "" else " — paste it on the page"
                Toast.makeText(context, "Code copied$where.$pinHint", Toast.LENGTH_LONG).show()
            }
            awaitingBalance = true
            uriHandler.openUri(v.balanceUrl)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = actions.onEdit) { Icon(Icons.Outlined.Edit, "Edit") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            val used = voucher?.markedUsed == true
                            DropdownMenuItem(
                                text = { Text(if (used) "Mark as not used" else "Mark as fully used") },
                                leadingIcon = { Icon(if (used) Icons.Outlined.Replay else Icons.Outlined.CheckCircle, null) },
                                onClick = { menuOpen = false; actions.onSetMarkedUsed(!used) },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete") },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                onClick = { menuOpen = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (voucher == null) return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GiftCardHero(voucher)
            Button(
                onClick = actions.onCheckout,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface),
            ) {
                Icon(Icons.Outlined.QrCode2, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Show at checkout", style = MaterialTheme.typography.titleMedium)
            }
            QuickActions(
                voucher = voucher,
                onRecordUse = { dialog = ValueDialog.RECORD_USE },
                onCorrectBalance = { dialog = ValueDialog.CORRECT_BALANCE },
                onCheckBalance = checkBalance,
            )
            CodeCard(voucher, pdfFile, renderPdf, onClick = actions.onCheckout)
            InfoSection(voucher)
            if (usages.isNotEmpty()) UsageHistory(voucher, usages)
        }
    }

    val type = voucher?.valueType ?: ValueType.AMOUNT
    val close = { dialog = ValueDialog.NONE }
    when (dialog) {
        ValueDialog.RECORD_USE, ValueDialog.AFTER_CHECKOUT -> ValueInputDialog(
            title = when {
                dialog == ValueDialog.AFTER_CHECKOUT && type == ValueType.UNITS -> "Did you use it? How many?"
                dialog == ValueDialog.AFTER_CHECKOUT -> "Did you use it? How much did you spend?"
                type == ValueType.UNITS -> "How many used?"
                else -> "How much did you spend?"
            },
            initial = if (type == ValueType.UNITS) "1" else "",
            withNote = true,
            type = type,
            dismissLabel = if (dialog == ValueDialog.AFTER_CHECKOUT) "Not used" else "Cancel",
            onDismiss = close,
            onConfirm = { value, note -> actions.onRecordUse(value, note); close() },
        )
        ValueDialog.CORRECT_BALANCE, ValueDialog.BALANCE_SEEN -> ValueInputDialog(
            title = if (dialog == ValueDialog.BALANCE_SEEN) "What balance did you see?" else "What is the remaining balance?",
            initial = voucher?.let { valueToInput(it.remainingValue, it.valueType) }.orEmpty(),
            withNote = false,
            type = type,
            dismissLabel = "Cancel",
            onDismiss = close,
            onConfirm = { value, _ -> actions.onCorrectBalance(value); close() },
        )
        ValueDialog.NONE -> Unit
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this voucher?") },
            text = { Text("The voucher, its history and the saved PDF are removed from this phone.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; actions.onDelete() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** The voucher drawn as a gift card in its brand colour: logo, remaining value, progress, expiry. */
@Composable
private fun GiftCardHero(voucher: Voucher) {
    val base = brandColor(voucher.brand)
    val content = contentColorOn(base)
    val gradient = Brush.linearGradient(listOf(base, lerp(base, Color.Black, 0.35f)))
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(gradient)
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandLogo(voucher, size = 52.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(voucher.brand, color = content, style = MaterialTheme.typography.titleLarge)
                    if (voucher.title.isNotBlank()) {
                        Text(
                            voucher.title,
                            color = content.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                formatValue(voucher, voucher.remainingValue),
                color = content,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            if (voucher.remainingValue != voucher.initialValue && voucher.initialValue > 0) {
                Text(
                    "left of ${formatValue(voucher, voucher.initialValue)}",
                    color = content.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { voucher.remainingValue.toFloat() / voucher.initialValue },
                    color = content,
                    trackColor = content.copy(alpha = 0.25f),
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpiryBadge(voucher, solid = true)
                Spacer(Modifier.width(10.dp))
                voucher.expiryDate?.let {
                    Text("Valid until ${it.format(DISPLAY_DATE)}", color = content.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun QuickActions(
    voucher: Voucher,
    onRecordUse: () -> Unit,
    onCorrectBalance: () -> Unit,
    onCheckBalance: () -> Unit,
) {
    val active = voucher.status() == VoucherStatus.ACTIVE
    val byPhone = voucher.balanceUrl.startsWith("tel:")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (active) QuickAction(Icons.Outlined.ShoppingBag, "Record use", Modifier.weight(1f), onRecordUse)
        QuickAction(Icons.Outlined.Tune, "Set balance", Modifier.weight(1f), onCorrectBalance)
        if (voucher.balanceUrl.isNotBlank()) {
            QuickAction(
                if (byPhone) Icons.Outlined.Phone else Icons.Outlined.Language,
                if (byPhone) "Call for balance" else "Check balance",
                Modifier.weight(1f),
                onCheckBalance,
            )
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 6.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** Barcode preview (or the original PDF page) with the code and PIN underneath. */
@Composable
private fun CodeCard(voucher: Voucher, pdfFile: File?, renderPdf: (File) -> Bitmap, onClick: () -> Unit) {
    val format = voucher.barcodeFormat
    val bitmap by produceState<Bitmap?>(null, voucher.barcodeValue, format, pdfFile) {
        value = withContext(Dispatchers.Default) {
            when {
                format != null && voucher.barcodeValue.isNotBlank() -> renderBarcode(voucher.barcodeValue, format, 900)
                pdfFile != null -> renderPdf(pdfFile)
                else -> null
            }
        }
    }
    SectionCard {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Barcode",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable(onClick = onClick)
                    .padding(12.dp),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (voucher.code.isNotBlank()) CopyRow("Code", voucher.code)
        if (voucher.pin.isNotBlank()) CopyRow("PIN", voucher.pin)
    }
}

@Composable
private fun CopyRow(label: String, value: String) {
    val context = LocalContext.current
    ListItem(
        overlineContent = { Text(label) },
        headlineContent = {
            Text(value, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
        },
        trailingContent = {
            IconButton(onClick = { copyToClipboard(context, label, value) }) {
                Icon(Icons.Outlined.ContentCopy, "Copy $label")
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

@Composable
private fun InfoSection(voucher: Voucher) {
    val uriHandler = LocalUriHandler.current
    val rows = buildList {
        if (voucher.issuer.isNotBlank()) add(Triple(Icons.Outlined.AccountBalance, "Bought via", voucher.issuer))
        if (voucher.orderRef.isNotBlank()) add(Triple(Icons.Outlined.Tag, "Order number", voucher.orderRef))
        if (voucher.notes.isNotBlank()) add(Triple(Icons.AutoMirrored.Outlined.Notes, "Notes", voucher.notes))
    }
    val links = buildList {
        if (voucher.websiteUrl.isNotBlank()) add(Triple(Icons.Outlined.Public, "Brand website", voucher.websiteUrl))
        if (voucher.supportUrl.isNotBlank()) add(Triple(Icons.Outlined.SupportAgent, "Voucher support", voucher.supportUrl))
    }
    if (rows.isEmpty() && links.isEmpty()) return
    SectionTitle("Details")
    SectionCard {
        rows.forEach { (icon, label, value) ->
            ListItem(
                leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                overlineContent = { Text(label) },
                headlineContent = { Text(value) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
        links.forEach { (icon, label, url) ->
            ListItem(
                leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text(label, color = MaterialTheme.colorScheme.primary) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { uriHandler.openUri(url) },
            )
        }
    }
}

@Composable
private fun UsageHistory(voucher: Voucher, usages: List<Usage>) {
    SectionTitle("History")
    SectionCard {
        usages.forEachIndexed { index, usage ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ListItem(
                headlineContent = { Text(usage.note.ifBlank { "Used" }) },
                supportingContent = { Text(usage.usedOn.format(DISPLAY_DATE)) },
                trailingContent = {
                    Text(
                        (if (usage.value < 0) "+" else "−") + formatValue(voucher, kotlin.math.abs(usage.value)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
    )
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(8.dp)) { content() }
    }
}

@Composable
private fun ValueInputDialog(
    title: String,
    initial: String,
    withNote: Boolean,
    type: ValueType,
    dismissLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (Long, String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    var note by remember { mutableStateOf("") }
    val parsed = parseUserValue(text, type)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (type == ValueType.AMOUNT) "Amount (€)" else "Count") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = text.isNotBlank() && parsed == null,
                    singleLine = true,
                )
                if (withNote) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let { onConfirm(it, note.trim()) } }, enabled = parsed != null) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
    )
}

/**
 * Calls [onReturn] when the app comes back to the foreground after having been left while [isWaiting] was true —
 * i.e. after the user went to the brand's website (or called) and came back.
 */
@Composable
private fun ReturnFromBrowserEffect(isWaiting: () -> Boolean, onReturn: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnReturn by rememberUpdatedState(onReturn)
    val currentIsWaiting by rememberUpdatedState(isWaiting)
    DisposableEffect(lifecycleOwner) {
        var leftApp = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> if (currentIsWaiting()) leftApp = true
                Lifecycle.Event.ON_RESUME -> if (leftApp) {
                    leftApp = false
                    currentOnReturn()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
