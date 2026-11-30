package fr.personal.mesbons.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.personal.mesbons.data.CodeFormat
import fr.personal.mesbons.data.ValueType
import fr.personal.mesbons.importer.DetectedBarcode
import fr.personal.mesbons.ui.common.DATE_FORMAT
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherEditScreen(
    viewModel: VoucherEditViewModel,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    onScanBarcode: ((DetectedBarcode) -> Unit) -> Unit,
) {
    val form = viewModel.form
    var showErrors by remember { mutableStateOf(false) }
    val error = viewModel.validationError()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isNew) "New voucher" else "Edit voucher") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        if (!viewModel.loaded) return@Scaffold
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (viewModel.fromImport) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text(
                        "Filled in from the PDF — check the values, then save.",
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            Field("Store / brand", form.brand) { v -> viewModel.update { it.copy(brand = v) } }
            Field("Description", form.title) { v -> viewModel.update { it.copy(title = v) } }

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ValueType.entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = form.valueType == type,
                        onClick = { viewModel.update { it.copy(valueType = type) } },
                        shape = SegmentedButtonDefaults.itemShape(index, ValueType.entries.size),
                    ) { Text(if (type == ValueType.AMOUNT) "Amount (€)" else "Tickets / items") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(
                    if (viewModel.isNew) "Value" else "Initial value", form.initialValue,
                    Modifier.weight(1f), KeyboardType.Decimal,
                ) { v -> viewModel.update { it.copy(initialValue = v) } }
                if (!viewModel.isNew) {
                    Field("Remaining", form.remainingValue, Modifier.weight(1f), KeyboardType.Decimal) { v ->
                        viewModel.update { it.copy(remainingValue = v) }
                    }
                }
            }
            if (form.valueType == ValueType.UNITS) {
                Field("Item name (e.g. place de cinéma)", form.unitLabel) { v ->
                    viewModel.update { it.copy(unitLabel = v) }
                }
            }
            ExpiryField(form.expiryDate?.format(DATE_FORMAT)) { date -> viewModel.update { it.copy(expiryDate = date) } }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Code", form.code, Modifier.weight(2f)) { v -> viewModel.update { it.copy(code = v) } }
                Field("PIN", form.pin, Modifier.weight(1f), KeyboardType.Number) { v ->
                    viewModel.update { it.copy(pin = v) }
                }
            }
            BarcodeSection(form, viewModel, onScanBarcode)
            Field("Balance check link or tel:number", form.balanceUrl, keyboardType = KeyboardType.Uri) { v ->
                viewModel.update { it.copy(balanceUrl = v) }
            }
            Field("Notes", form.notes, singleLine = false) { v -> viewModel.update { it.copy(notes = v) } }

            if (showErrors && error != null) {
                Text(error, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { showErrors = true; viewModel.save(onSaved) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
    }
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
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpiryField(text: String?, onPick: (java.time.LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.CalendarMonth, null)
        Text("  " + (text?.let { "Valid until $it" } ?: "Set expiry date"))
    }
    if (open) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { onPick(null); open = false }) { Text("No expiry") }
            },
        ) { DatePicker(state) }
    }
}

@Composable
private fun BarcodeSection(
    form: VoucherForm,
    viewModel: VoucherEditViewModel,
    onScanBarcode: ((DetectedBarcode) -> Unit) -> Unit,
) {
    var formatMenu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Barcode shown at checkout", style = MaterialTheme.typography.titleSmall)
            Field("Barcode content", form.barcodeValue) { v -> viewModel.update { it.copy(barcodeValue = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { formatMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(form.barcodeFormat?.name ?: "Format")
                    }
                    DropdownMenu(expanded = formatMenu, onDismissRequest = { formatMenu = false }) {
                        CodeFormat.entries.forEach { format ->
                            DropdownMenuItem(text = { Text(format.name) }, onClick = {
                                viewModel.update { it.copy(barcodeFormat = format) }
                                formatMenu = false
                            })
                        }
                    }
                }
                OutlinedButton(onClick = {
                    onScanBarcode { scanned ->
                        viewModel.update {
                            it.copy(
                                barcodeFormat = scanned.format,
                                barcodeValue = scanned.value,
                                code = it.code.ifBlank { scanned.value },
                            )
                        }
                    }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.QrCodeScanner, null)
                    Text(" Scan")
                }
            }
            Text(
                "Leave empty to show the original PDF at checkout instead.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
