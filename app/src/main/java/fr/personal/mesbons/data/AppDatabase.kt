package fr.personal.mesbons.data

import android.content.Context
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

@Database(entities = [Voucher::class, Usage::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun voucherDao(): VoucherDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "mes-bons.db").build()
    }
}
