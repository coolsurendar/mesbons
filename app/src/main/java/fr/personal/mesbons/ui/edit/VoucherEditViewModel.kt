package fr.personal.mesbons.ui.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.personal.mesbons.AppContainer
import fr.personal.mesbons.data.CodeFormat
import fr.personal.mesbons.data.ValueType
import fr.personal.mesbons.data.Voucher
import fr.personal.mesbons.importer.ImportResult
import fr.personal.mesbons.ui.common.parseUserValue
import fr.personal.mesbons.ui.common.valueToInput
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Text-field state of the edit form. Values stay as typed strings until saved. */
data class VoucherForm(
    val brand: String = "",
    val title: String = "",
    val valueType: ValueType = ValueType.AMOUNT,
    val initialValue: String = "",
    val remainingValue: String = "",
    val unitLabel: String = "",
    val expiryDate: LocalDate? = null,
    val code: String = "",
    val pin: String = "",
    val barcodeFormat: CodeFormat? = null,
    val barcodeValue: String = "",
    val balanceUrl: String = "",
    val notes: String = "",
) {
    companion object {
        fun from(v: Voucher) = VoucherForm(
            brand = v.brand,
            title = v.title,
            valueType = v.valueType,
            initialValue = valueToInput(v.initialValue, v.valueType),
            remainingValue = valueToInput(v.remainingValue, v.valueType),
            unitLabel = v.unitLabel,
            expiryDate = v.expiryDate,
            code = v.code,
            pin = v.pin,
            barcodeFormat = v.barcodeFormat,
            barcodeValue = v.barcodeValue,
            balanceUrl = v.balanceUrl,
            notes = v.notes,
        )
    }
}

fun ImportResult.toVoucher(): Voucher = Voucher(
    brand = parsed.brand,
    title = parsed.title,
    valueType = parsed.valueType,
    initialValue = parsed.value ?: 0,
    remainingValue = parsed.value ?: 0,
    unitLabel = parsed.unitLabel,
    // A scanned barcode usually *is* the code when nothing else was found.
    code = parsed.code.ifBlank { barcode?.value.orEmpty() },
    pin = parsed.pin,
    barcodeFormat = barcode?.format,
    barcodeValue = barcode?.value.orEmpty(),
    expiryDate = parsed.expiryDate,
    orderRef = parsed.orderRef,
    issuer = parsed.issuer,
    balanceUrl = parsed.balanceUrl,
    websiteUrl = parsed.websiteUrl,
    supportUrl = parsed.supportUrl,
)

class VoucherEditViewModel(
    private val container: AppContainer,
    private val voucherId: Long,
) : ViewModel() {
    private val repository = container.repository
    private var base = Voucher(brand = "")
    private var pdfBytes: ByteArray? = null

    val isNew = voucherId == 0L
    var form by mutableStateOf(VoucherForm())
        private set
    var loaded by mutableStateOf(false)
        private set
    var fromImport by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            if (!isNew) {
                repository.get(voucherId)?.let { base = it }
            } else {
                container.pendingImport?.let { import ->
                    container.pendingImport = null
                    pdfBytes = import.pdfBytes
                    base = import.toVoucher()
                    fromImport = true
                }
            }
            form = VoucherForm.from(base)
            loaded = true
        }
    }

    fun update(transform: (VoucherForm) -> VoucherForm) {
        form = transform(form)
    }

    /** First problem preventing save, or null when the form is valid. */
    fun validationError(): String? = when {
        form.brand.isBlank() -> "Enter the store or brand"
        parseUserValue(form.initialValue, form.valueType) == null -> "Enter the voucher value"
        !isNew && parseUserValue(form.remainingValue, form.valueType) == null -> "Enter the remaining value"
        form.code.isBlank() && form.barcodeValue.isBlank() -> "Enter the code or scan the barcode"
        else -> null
    }

    fun save(onSaved: (Long) -> Unit) {
        if (validationError() != null) return
        val initial = parseUserValue(form.initialValue, form.valueType)!!
        val remaining = if (isNew) initial else parseUserValue(form.remainingValue, form.valueType)!!
        val voucher = base.copy(
            brand = form.brand.trim(),
            title = form.title.trim(),
            valueType = form.valueType,
            initialValue = initial,
            remainingValue = remaining,
            unitLabel = form.unitLabel.trim(),
            expiryDate = form.expiryDate,
            code = form.code.trim(),
            pin = form.pin.trim(),
            barcodeFormat = form.barcodeFormat.takeIf { form.barcodeValue.isNotBlank() },
            barcodeValue = form.barcodeValue.trim(),
            balanceUrl = form.balanceUrl.trim(),
            notes = form.notes.trim(),
            // A new expiry date means the reminders start over.
            lastReminderDays = if (form.expiryDate == base.expiryDate) base.lastReminderDays else null,
        )
        viewModelScope.launch { onSaved(repository.save(voucher, pdfBytes)) }
    }
}
