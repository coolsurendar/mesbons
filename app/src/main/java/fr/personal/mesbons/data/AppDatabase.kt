package fr.personal.mesbons.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun fromDate(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun toDate(epochDay: Long?): LocalDate? = epochDay?.let(LocalDate::ofEpochDay)

    /** File names never contain a newline, so it is a safe separator. */
    @TypeConverter
    fun fromList(values: List<String>): String = values.joinToString("\n")

    @TypeConverter
    fun toList(value: String): List<String> = if (value.isEmpty()) emptyList() else value.split("\n")
}

@Dao
abstract class ReceiptDao {
    @Query("SELECT * FROM receipts ORDER BY purchaseDate DESC, id DESC")
    abstract fun observeAll(): Flow<List<Receipt>>

    @Query("SELECT * FROM receipts WHERE id = :id")
    abstract fun observe(id: Long): Flow<Receipt?>

    @Query("SELECT * FROM receipts WHERE id = :id")
    abstract suspend fun get(id: Long): Receipt?

    @Query("SELECT * FROM receipts")
    abstract suspend fun getAll(): List<Receipt>

    @Insert
    abstract suspend fun insert(receipt: Receipt): Long

    @Update
    abstract suspend fun update(receipt: Receipt)

    @Delete
    abstract suspend fun delete(receipt: Receipt)
}

@Dao
abstract class VoucherDao {
    @Query("SELECT * FROM vouchers ORDER BY expiryDate IS NULL, expiryDate ASC, brand ASC")
    abstract fun observeAll(): Flow<List<Voucher>>

    @Query("SELECT * FROM vouchers WHERE id = :id")
    abstract fun observe(id: Long): Flow<Voucher?>

    @Query("SELECT * FROM vouchers WHERE id = :id")
    abstract suspend fun get(id: Long): Voucher?

    @Query("SELECT * FROM vouchers")
    abstract suspend fun getAll(): List<Voucher>

    @Query("SELECT * FROM vouchers WHERE code = :code AND code != '' LIMIT 1")
    abstract suspend fun findByCode(code: String): Voucher?

    @Insert
    abstract suspend fun insert(voucher: Voucher): Long

    @Update
    abstract suspend fun update(voucher: Voucher)

    @Delete
    abstract suspend fun delete(voucher: Voucher)

    @Query("SELECT * FROM usages WHERE voucherId = :voucherId ORDER BY usedOn DESC, id DESC")
    abstract fun observeUsages(voucherId: Long): Flow<List<Usage>>

    @Insert
    abstract suspend fun insertUsage(usage: Usage): Long

    @Transaction
    open suspend fun applyUsage(voucher: Voucher, usage: Usage) {
        insertUsage(usage)
        update(voucher.copy(remainingValue = (voucher.remainingValue - usage.value).coerceAtLeast(0)))
    }
}

/** v2 adds receipts; the migration only creates the new table, so existing vouchers are kept. */
@Database(
    entities = [Voucher::class, Usage::class, Receipt::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun voucherDao(): VoucherDao
    abstract fun receiptDao(): ReceiptDao

    companion object {
        const val NAME = "mes-bons.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
    }
}
