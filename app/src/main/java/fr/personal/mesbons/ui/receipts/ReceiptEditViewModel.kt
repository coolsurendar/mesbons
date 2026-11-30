package fr.personal.mesbons.ui.receipts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.personal.mesbons.AppContainer
import fr.personal.mesbons.data.Receipt
import fr.personal.mesbons.data.ReceiptCategory
import fr.personal.mesbons.ui.common.parseUserValue
import fr.personal.mesbons.ui.common.valueToInput
import fr.personal.mesbons.data.ValueType
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Warranty presets in years; 0 means none. 2 years is the French legal conformity guarantee on new goods. */
val WARRANTY_PRESETS = listOf(0, 1, 2, 3, 5)
const val DEFAULT_WARRANTY_YEARS = 2

/** Return-window presets in days; 0 means none. */
val RETURN_PRESETS = listOf(0, 14, 30)

data class ReceiptForm(
    val product: String = "",
    val store: String = "",
    val category: ReceiptCategory = ReceiptCategory.OTHER,
    val purchaseDate: LocalDate = LocalDate.now(),
    val price: String = "",
    /** One of [WARRANTY_PRESETS], or null for a custom end date. */
    val warrantyYears: Int? = DEFAULT_WARRANTY_YEARS,
    val warrantyEnd: LocalDate? = LocalDate.now().plusYears(DEFAULT_WARRANTY_YEARS.toLong()),
    /** One of [RETURN_PRESETS], or null for a custom date. */
    val returnDays: Int? = 0,
    val returnBy: LocalDate? = null,
    val notes: String = "",
    val images: List<String> = emptyList(),
) {
    fun withPurchaseDate(date: LocalDate) = copy(
        purchaseDate = date,
        warrantyEnd = warrantyYears?.let { presetWarranty(date, it) } ?: warrantyEnd,
        returnBy = returnDays?.let { presetReturn(date, it) } ?: returnBy,
    )

    fun withWarrantyYears(years: Int) = copy(warrantyYears = years, warrantyEnd = presetWarranty(purchaseDate, years))
    fun withCustomWarranty(end: LocalDate?) = copy(warrantyYears = if (end == null) 0 else null, warrantyEnd = end)
    fun withReturnDays(days: Int) = copy(returnDays = days, returnBy = presetReturn(purchaseDate, days))
    fun withCustomReturn(date: LocalDate?) = copy(returnDays = if (date == null) 0 else null, returnBy = date)

    companion object {
        fun presetWarranty(purchase: LocalDate, years: Int): LocalDate? = if (years == 0) null else purchase.plusYears(years.toLong())
        fun presetReturn(purchase: LocalDate, days: Int): LocalDate? = if (days == 0) null else purchase.plusDays(days.toLong())

        fun from(r: Receipt) = ReceiptForm(
            product = r.product,
            store = r.store,
            category = r.category,
            purchaseDate = r.purchaseDate,
            price = r.priceCents?.let { valueToInput(it, ValueType.AMOUNT) }.orEmpty(),
            warrantyYears = WARRANTY_PRESETS.firstOrNull { presetWarranty(r.purchaseDate, it) == r.warrantyEnd },
            warrantyEnd = r.warrantyEnd,
            returnDays = RETURN_PRESETS.firstOrNull { presetReturn(r.purchaseDate, it) == r.returnBy },
            returnBy = r.returnBy,
            notes = r.notes,
            images = r.imageFiles,
        )
    }
}

class ReceiptEditViewModel(private val container: AppContainer, private val receiptId: Long) : ViewModel() {
    private val repository = container.receipts
    private var base = Receipt()
    /** Files stored during this edit; deleted again if the user leaves without saving. */
    private val addedFiles = mutableListOf<String>()
    /** Existing photos the user removed; deleted only once the change is saved. */
    private val removedFiles = mutableListOf<String>()
    private var saved = false

    val isNew = receiptId == 0L
    var form by mutableStateOf(ReceiptForm())
        private set
    var loaded by mutableStateOf(false)
        private set
    var fromImport by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            if (!isNew) {
                repository.get(receiptId)?.let { base = it; form = ReceiptForm.from(it) }
            } else {
                val draft = container.pendingReceipt
                container.pendingReceipt = null
                var start = ReceiptForm()
                if (draft != null) {
                    fromImport = true
                    addedFiles += draft.imageFiles + listOfNotNull(draft.pdfFileName)
                    base = base.copy(pdfFileName = draft.pdfFileName)
                    start = start.copy(
                        store = draft.parsed.store,
                        price = draft.parsed.totalCents?.let { valueToInput(it, ValueType.AMOUNT) }.orEmpty(),
                        images = draft.imageFiles,
                    ).withPurchaseDate(draft.parsed.purchaseDate ?: LocalDate.now())
                }
                form = start
            }
            loaded = true
        }
    }

    fun update(transform: (ReceiptForm) -> ReceiptForm) {
        form = transform(form)
    }

    fun addImages(names: List<String>) {
        addedFiles += names
        form = form.copy(images = form.images + names)
    }

    fun removeImage(name: String) {
        form = form.copy(images = form.images - name)
        if (addedFiles.remove(name)) repository.files.delete(listOf(name)) else removedFiles += name
    }

    fun validationError(): String? = when {
        form.product.isBlank() && form.store.isBlank() -> "Enter what you bought or the store"
        form.price.isNotBlank() && parseUserValue(form.price, ValueType.AMOUNT) == null -> "The price isn't a valid amount"
        else -> null
    }

    fun save(onSaved: (Long) -> Unit) {
        if (validationError() != null) return
        val receipt = base.copy(
            product = form.product.trim(),
            store = form.store.trim(),
            category = form.category,
            purchaseDate = form.purchaseDate,
            priceCents = form.price.takeIf { it.isNotBlank() }?.let { parseUserValue(it, ValueType.AMOUNT) },
            warrantyEnd = form.warrantyEnd,
            returnBy = form.returnBy,
            notes = form.notes.trim(),
            imageFiles = form.images,
            // New dates mean the reminders start over.
            lastWarrantyReminderDays = base.lastWarrantyReminderDays.takeIf { form.warrantyEnd == base.warrantyEnd },
            lastReturnReminderDays = base.lastReturnReminderDays.takeIf { form.returnBy == base.returnBy },
        )
        viewModelScope.launch {
            val id = repository.save(receipt)
            repository.files.delete(removedFiles)
            saved = true
            onSaved(id)
        }
    }

    override fun onCleared() {
        if (!saved) repository.files.delete(addedFiles)
    }
}
