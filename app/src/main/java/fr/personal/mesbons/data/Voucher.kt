package fr.personal.mesbons.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How the value of a voucher is counted. */
enum class ValueType {
    /** Money. Values are stored in cents. */
    AMOUNT,

    /** A number of items, e.g. cinema seats. */
    UNITS,
}

/** Barcode symbologies we can both detect (ML Kit) and render (ZXing). Names match ZXing's enum. */
enum class CodeFormat { QR_CODE, CODE_128, CODE_39, CODE_93, EAN_13, EAN_8, UPC_A, ITF, PDF_417, DATA_MATRIX, AZTEC }

enum class VoucherStatus { ACTIVE, USED, EXPIRED }

@Entity(tableName = "vouchers", indices = [Index(value = ["code"])])
data class Voucher(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val brand: String,
    val title: String = "",
    val valueType: ValueType = ValueType.AMOUNT,
    /** Cents for [ValueType.AMOUNT], item count for [ValueType.UNITS]. */
    val initialValue: Long = 0,
    val remainingValue: Long = 0,
    /** Label for [ValueType.UNITS], e.g. "place de cinéma". */
    val unitLabel: String = "",
    val code: String = "",
    val pin: String = "",
    val barcodeFormat: CodeFormat? = null,
    val barcodeValue: String = "",
    val expiryDate: LocalDate? = null,
    val orderRef: String = "",
    val issuer: String = "",
    val balanceUrl: String = "",
    val websiteUrl: String = "",
    val supportUrl: String = "",
    val notes: String = "",
    /** File name of the original PDF inside the app's private storage. */
    val pdfFileName: String? = null,
    /** Set by the user when the voucher is consumed but the balance isn't tracked precisely. */
    val markedUsed: Boolean = false,
    /** Smallest reminder threshold (days before expiry) already notified, so each one fires once. */
    val lastReminderDays: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun daysLeft(today: LocalDate = LocalDate.now()): Long? =
        expiryDate?.let { ChronoUnit.DAYS.between(today, it) }

    fun status(today: LocalDate = LocalDate.now()): VoucherStatus = when {
        markedUsed || remainingValue <= 0 -> VoucherStatus.USED
        expiryDate != null && expiryDate.isBefore(today) -> VoucherStatus.EXPIRED
        else -> VoucherStatus.ACTIVE
    }
}

@Entity(
    tableName = "usages",
    foreignKeys = [
        ForeignKey(
            entity = Voucher::class,
            parentColumns = ["id"],
            childColumns = ["voucherId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("voucherId")],
)
data class Usage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val voucherId: Long,
    /** Same unit as the voucher's value. Negative when a balance correction increased it. */
    val value: Long,
    val usedOn: LocalDate = LocalDate.now(),
    val note: String = "",
)
