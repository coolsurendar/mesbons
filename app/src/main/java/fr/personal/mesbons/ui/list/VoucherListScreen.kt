package fr.personal.mesbons.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.outlined.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.personal.mesbons.data.ValueType
import fr.personal.mesbons.data.Voucher
import fr.personal.mesbons.data.VoucherStatus
import fr.personal.mesbons.ui.common.BrandLogo
import fr.personal.mesbons.ui.common.DISPLAY_DATE
import fr.personal.mesbons.ui.common.ExpiryBadge
import fr.personal.mesbons.ui.common.brandColor
import fr.personal.mesbons.ui.common.formatCents
import fr.personal.mesbons.ui.common.formatValue
import java.time.LocalDate

private enum class Filter(val label: String, val status: VoucherStatus?) {
    ACTIVE("Active", VoucherStatus.ACTIVE),
    USED("Used", VoucherStatus.USED),
    EXPIRED("Expired", VoucherStatus.EXPIRED),
    ALL("All", null),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherListScreen(
    vouchers: List<Voucher>,
    onOpen: (Long) -> Unit,
    onImportPdf: () -> Unit,
    onScan: () -> Unit,
    onAddManually: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    var filter by rememberSaveable { mutableStateOf(Filter.ACTIVE) }
    var addSheet by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val shown = vouchers.filter { filter.status == null || it.status(today) == filter.status }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { addSheet = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add voucher") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                    Text("Mes Bons", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, "Backup & settings") }
                }
            }
            item { SummaryCard(vouchers, today) }
            if (vouchers.isEmpty()) {
                item { EmptyState(onImportPdf) }
            } else {
                item { FilterRow(vouchers, today, filter) { filter = it } }
                if (shown.isEmpty()) {
                    item {
                        Text(
                            "No ${filter.label.lowercase()} vouchers",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        )
                    }
                }
                items(shown, key = { it.id }) { voucher -> VoucherRow(voucher) { onOpen(voucher.id) } }
            }
        }
    }

    if (addSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { addSheet = false }, sheetState = sheetState) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(
                    "Add a voucher",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                AddOption(Icons.Outlined.PictureAsPdf, "Import a PDF", "Fills everything in from the voucher file") {
                    addSheet = false; onImportPdf()
                }
                AddOption(Icons.Outlined.QrCodeScanner, "Scan a barcode", "For paper vouchers and cards") {
                    addSheet = false; onScan()
                }
                AddOption(Icons.Outlined.EditNote, "Enter manually", "Type the code and value yourself") {
                    addSheet = false; onAddManually()
                }
            }
        }
    }
}

@Composable
private fun AddOption(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(subtitle) },
        leadingContent = { IconCircle(icon) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp),
    )
}

@Composable
private fun IconCircle(icon: ImageVector, size: Int = 44) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(vouchers: List<Voucher>, today: LocalDate) {
    val active = vouchers.filter { it.status(today) == VoucherStatus.ACTIVE }
    val money = active.filter { it.valueType == ValueType.AMOUNT }.sumOf { it.remainingValue }
    val tickets = active.filter { it.valueType == ValueType.UNITS }.sumOf { it.remainingValue }
    val expiringSoon = active.count { (it.daysLeft(today) ?: Long.MAX_VALUE) <= 30 }
    val gradient = Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF7C3AED)))

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(gradient)
            .padding(20.dp),
    ) {
        Column {
            Text("Available to spend", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                formatCents(money),
                color = Color.White,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroChip(Icons.Outlined.ConfirmationNumber, "${active.size} active")
                if (tickets > 0) HeroChip(Icons.Outlined.LocalActivity, "+ $tickets ticket${if (tickets > 1) "s" else ""}")
                if (expiringSoon > 0) HeroChip(Icons.Outlined.NotificationsActive, "$expiringSoon expiring soon")
            }
        }
    }
}

@Composable
private fun HeroChip(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun FilterRow(vouchers: List<Voucher>, today: LocalDate, selected: Filter, onSelect: (Filter) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp),
    ) {
        Filter.entries.forEach { f ->
            val count = vouchers.count { f.status == null || it.status(today) == f.status }
            FilterChip(
                selected = selected == f,
                onClick = { onSelect(f) },
                label = { Text("${f.label}  $count") },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                    selectedLabelColor = MaterialTheme.colorScheme.surface,
                ),
            )
        }
    }
}

@Composable
private fun VoucherRow(voucher: Voucher, onClick: () -> Unit) {
    val isAmount = voucher.valueType == ValueType.AMOUNT
    val showProgress = isAmount && voucher.initialValue > 0 && voucher.remainingValue < voucher.initialValue
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandLogo(voucher, size = 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(voucher.brand, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        voucher.expiryDate?.let { "Expires ${it.format(DISPLAY_DATE)}" } ?: "No expiry date",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    ExpiryBadge(voucher)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatValue(voucher, voucher.remainingValue).let { if (isAmount) it else it.substringBefore(" ") },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (isAmount) "left" else voucher.unitLabel.ifBlank { "tickets" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (showProgress) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { voucher.remainingValue.toFloat() / voucher.initialValue },
                    color = brandColor(voucher.brand),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyState(onImportPdf: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
    ) {
        IconCircle(Icons.Outlined.ConfirmationNumber, size = 72)
        Spacer(Modifier.height(16.dp))
        Text("No vouchers yet", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            "Share a voucher PDF to Mes Bons from your email or files, or import one here.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(20.dp))
        FilledTonalButton(onClick = onImportPdf) {
            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Import a PDF")
        }
    }
}
