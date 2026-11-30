package fr.personal.mesbons.ui.receipts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.personal.mesbons.data.ReceiptCategory
import fr.personal.mesbons.ui.common.DISPLAY_DATE
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReceiptEditScreen(
    viewModel: ReceiptEditViewModel,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    onScanMore: ((List<String>) -> Unit) -> Unit,
    onPickMore: ((List<String>) -> Unit) -> Unit,
) {
    val form = viewModel.form
    var showErrors by remember { mutableStateOf(false) }
    val error = viewModel.validationError()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isNew) "New receipt" else "Edit receipt") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        if (!viewModel.loaded) return@Scaffold
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (viewModel.fromImport) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.size(10.dp))
                        Text("Store, date and total were read from the receipt. Check them and add what you bought.")
                    }
                }
            }
            PhotosRow(
                images = form.images,
                onRemove = viewModel::removeImage,
                onScan = { onScanMore(viewModel::addImages) },
                onPick = { onPickMore(viewModel::addImages) },
            )
            Field("What did you buy?", form.product) { v -> viewModel.update { it.copy(product = v) } }
            Field("Store", form.store) { v -> viewModel.update { it.copy(store = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Purchase date", form.purchaseDate, Modifier.weight(1f)) { d ->
                    d?.let { date -> viewModel.update { it.withPurchaseDate(date) } }
                }
                Field("Price (€)", form.price, Modifier.weight(1f), KeyboardType.Decimal) { v -> viewModel.update { it.copy(price = v) } }
            }

            SectionLabel("Category")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReceiptCategory.entries.forEach { c ->
                    FilterChip(selected = form.category == c, onClick = { viewModel.update { it.copy(category = c) } }, label = { Text(c.label) })
                }
            }

            SectionLabel("Warranty")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WARRANTY_PRESETS.forEach { years ->
                    FilterChip(
                        selected = form.warrantyYears == years,
                        onClick = { viewModel.update { it.withWarrantyYears(years) } },
                        label = { Text(warrantyLabel(years)) },
                    )
                }
                CustomDateChip(form.warrantyYears == null, form.warrantyEnd) { d -> viewModel.update { it.withCustomWarranty(d) } }
            }
            form.warrantyEnd?.let { Hint("Covered until ${it.format(DISPLAY_DATE)} — you'll be reminded 30 and 7 days before.") }

            SectionLabel("Return window")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RETURN_PRESETS.forEach { days ->
                    FilterChip(
                        selected = form.returnDays == days,
                        onClick = { viewModel.update { it.withReturnDays(days) } },
                        label = { Text(if (days == 0) "None" else "$days days") },
                    )
                }
                CustomDateChip(form.returnDays == null, form.returnBy) { d -> viewModel.update { it.withCustomReturn(d) } }
            }
            form.returnBy?.let { Hint("Can be returned until ${it.format(DISPLAY_DATE)}.") }

            Field("Notes (serial number, where it's used...)", form.notes, singleLine = false) { v ->
                viewModel.update { it.copy(notes = v) }
            }
            if (showErrors && error != null) Text(error, color = MaterialTheme.colorScheme.error)
            Button(
                onClick = { showErrors = true; viewModel.save(onSaved) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Save receipt") }
        }
    }
}

private fun warrantyLabel(years: Int) = when (years) {
    0 -> "None"
    1 -> "1 year"
    DEFAULT_WARRANTY_YEARS -> "2 years (legal)"
    else -> "$years years"
}

@Composable
private fun PhotosRow(images: List<String>, onRemove: (String) -> Unit, onScan: () -> Unit, onPick: () -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(images, key = { it }) { name ->
            Box {
                ReceiptPhoto(
                    name = name,
                    maxEdge = 300,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 84.dp, height = 112.dp).clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                Box(
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)).clickable { onRemove(name) },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Close, "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp)) }
            }
        }
        item { AddTile(Icons.Outlined.DocumentScanner, "Scan", onScan) }
        item { AddTile(Icons.Outlined.AddPhotoAlternate, "Photos", onPick) }
    }
}

@Composable
private fun AddTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(width = 84.dp, height = 112.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    )
}

/** Looks like the other text fields; tapping it opens a date picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, date: LocalDate?, modifier: Modifier, onPick: (LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = date?.format(DISPLAY_DATE).orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        // Transparent layer on top so a tap anywhere opens the picker instead of focusing the field.
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)).clickable { open = true })
    }
    if (open) DatePick(date, onDismiss = { open = false }) { onPick(it); open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomDateChip(selected: Boolean, date: LocalDate?, onPick: (LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FilterChip(
        selected = selected,
        onClick = { open = true },
        label = { Text(if (selected && date != null) date.format(DISPLAY_DATE) else "Other date") },
        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null, modifier = Modifier.size(16.dp)) },
    )
    if (open) DatePick(date, onDismiss = { open = false }) { onPick(it); open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePick(initial: LocalDate?, onDismiss: () -> Unit, onConfirm: (LocalDate?) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onConfirm(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() })
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}
