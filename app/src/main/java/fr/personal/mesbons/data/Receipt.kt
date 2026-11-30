package fr.personal.mesbons.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ReceiptCategory(val label: String) {
    ELECTRONICS("Electronics"),
    APPLIANCES("Appliances"),
    HOME("Home & DIY"),
    CLOTHING("Clothing"),
    SPORTS("Sports"),
    OTHER("Other"),
}

enum class WarrantyStatus { UNDER_WARRANTY, ENDING_SOON, EXPIRED, NONE }

/** A purchase receipt or invoice kept for its warranty or return window. */
@Entity(tableName = "receipts")
data class Receipt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val product: String = "",
    val store: String = "",
    val category: ReceiptCategory = ReceiptCategory.OTHER,
    val purchaseDate: LocalDate = LocalDate.now(),
    val priceCents: Long? = null,
    val warrantyEnd: LocalDate? = null,
    /** Last day the item can be brought back to the store, if that matters. */
    val returnBy: LocalDate? = null,
    val notes: String = "",
    /** Photos of the receipt (file names in the app's receipts folder), first one is the cover. */
    val imageFiles: List<String> = emptyList(),
    /** Original PDF (scanned or invoice), if any. */
    val pdfFileName: String? = null,
    val archived: Boolean = false,
    val lastWarrantyReminderDays: Int? = null,
    val lastReturnReminderDays: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun title(): String = product.ifBlank { store.ifBlank { "Receipt" } }

    fun warrantyDaysLeft(today: LocalDate = LocalDate.now()): Long? =
        warrantyEnd?.let { ChronoUnit.DAYS.between(today, it) }

    fun returnDaysLeft(today: LocalDate = LocalDate.now()): Long? =
        returnBy?.let { ChronoUnit.DAYS.between(today, it) }

    fun warrantyStatus(today: LocalDate = LocalDate.now()): WarrantyStatus {
        val days = warrantyDaysLeft(today) ?: return WarrantyStatus.NONE
        return when {
            days < 0 -> WarrantyStatus.EXPIRED
            days <= 30 -> WarrantyStatus.ENDING_SOON
            else -> WarrantyStatus.UNDER_WARRANTY
        }
    }

    /** True while the return window is still open. */
    fun canStillReturn(today: LocalDate = LocalDate.now()): Boolean = (returnDaysLeft(today) ?: -1) >= 0
}
