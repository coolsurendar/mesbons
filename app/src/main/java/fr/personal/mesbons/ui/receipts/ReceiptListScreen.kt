package fr.personal.mesbons.ui.receipts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.personal.mesbons.data.Receipt
import fr.personal.mesbons.data.WarrantyStatus
import fr.personal.mesbons.ui.common.DISPLAY_DATE
import fr.personal.mesbons.ui.common.formatCents
import java.time.LocalDate
import java.util.Locale

private enum class ReceiptFilter(val label: String) {
    WARRANTY("Under warranty"),
    RETURNABLE("Can return"),
    ENDED("Ended"),
    ARCHIVED("Archived"),
    ALL("All"),
    ;

    fun matches(r: Receipt, today: LocalDate): Boolean = when (this) {
        WARRANTY -> !r.archived && r.warrantyStatus(today).let { it == WarrantyStatus.UNDER_WARRANTY || it == WarrantyStatus.ENDING_SOON }
        RETURNABLE -> !r.archived && r.canStillReturn(today)
        ENDED -> !r.archived && r.warrantyStatus(today).let { it == WarrantyStatus.EXPIRED || it == WarrantyStatus.NONE }
        ARCHIVED -> r.archived
        ALL -> true
    }
}

/** Callbacks for the "Add receipt" sheet. */
data class AddReceiptActions(
    val onScan: () -> Unit,
    val onPickPhotos: () -> Unit,
    val onImportPdf: () -> Unit,
    val onManual: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptListScreen(
    receipts: List<Receipt>,
    onOpen: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    add: AddReceiptActions,
) {
    var filter by rememberSaveable { mutableStateOf(ReceiptFilter.WARRANTY) }
    var query by rememberSaveable { mutableStateOf("") }
    var addSheet by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val searching = query.isNotBlank()
    val shown = receipts.filter { r ->
        if (searching) matchesQuery(r, query) else filter.matches(r, today)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { addSheet = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add receipt") },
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Receipts", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, "Backup & settings") }
                }
            }
            if (receipts.isEmpty()) {
                item { EmptyReceipts(add.onScan) }
            } else {
                item { SearchField(query) { query = it } }
                if (!searching) {
                    item { FilterRow(receipts, today, filter) { filter = it } }
                }
                if (shown.isEmpty()) {
                    item {
                        Text(
                            if (searching) "No receipt matches “$query”" else "Nothing here",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        )
                    }
                }
                items(shown, key = { it.id }) { receipt -> ReceiptRow(receipt) { onOpen(receipt.id) } }
            }
        }
    }

    if (addSheet) {
        ModalBottomSheet(
            onDismissRequest = { addSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                Text("Add a receipt", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                SheetOption(Icons.Outlined.DocumentScanner, "Scan a receipt", "Camera scan, auto-cropped, several pages") { addSheet = false; add.onScan() }
                SheetOption(Icons.Outlined.PhotoLibrary, "Choose photos", "Receipts you already photographed") { addSheet = false; add.onPickPhotos() }
                SheetOption(Icons.Outlined.PictureAsPdf, "Import a PDF invoice", "Online orders: Amazon, Fnac, Darty...") { addSheet = false; add.onImportPdf() }
                SheetOption(Icons.Outlined.EditNote, "Enter manually", "No photo, just the details") { addSheet = false; add.onManual() }
            }
        }
    }
}

private fun matchesQuery(r: Receipt, query: String): Boolean {
    val q = query.trim().lowercase(Locale.FRENCH)
    return listOf(r.product, r.store, r.notes, r.category.label).any { q in it.lowercase(Locale.FRENCH) }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Search product, store, notes") },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, "Clear") }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FilterRow(receipts: List<Receipt>, today: LocalDate, selected: ReceiptFilter, onSelect: (ReceiptFilter) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        ReceiptFilter.entries.forEach { f ->
            FilterChip(
                selected = selected == f,
                onClick = { onSelect(f) },
                label = { Text("${f.label}  ${receipts.count { f.matches(it, today) }}") },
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
private fun ReceiptRow(receipt: Receipt, onClick: () -> Unit) {
    val today = LocalDate.now()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ReceiptThumbnail(receipt, size = 60.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(receipt.title(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(receipt.store.takeIf { it.isNotBlank() && it != receipt.title() }, receipt.purchaseDate.format(DISPLAY_DATE))
                        .filterNotNull().joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WarrantyBadge(receipt)
                    receipt.returnDaysLeft(today)?.takeIf { it >= 0 }?.let { ReturnBadge(it) }
                }
            }
            receipt.priceCents?.let {
                Text(formatCents(it), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ReturnBadge(daysLeft: Long) {
    val color = Color(0xFF3D5AFE)
    Text(
        if (daysLeft == 0L) "Return today" else "Return: ${daysLeft}d",
        color = color,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.background(color.copy(alpha = 0.10f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun SheetOption(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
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
        Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
}

@Composable
private fun EmptyReceipts(onScan: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 48.dp)) {
        IconCircle(Icons.AutoMirrored.Outlined.ReceiptLong, size = 72)
        Spacer(Modifier.height(16.dp))
        Text("Keep your receipts safe", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            "Paper receipts fade. Scan them here and get a reminder before the warranty ends.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(20.dp))
        FilledTonalButton(onClick = onScan) {
            Icon(Icons.Outlined.DocumentScanner, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Scan a receipt")
        }
    }
}
