package fr.personal.mesbons.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.personal.mesbons.MainActivity
import fr.personal.mesbons.MesBonsApp
import fr.personal.mesbons.R
import fr.personal.mesbons.data.Voucher
import fr.personal.mesbons.data.VoucherStatus
import fr.personal.mesbons.ui.common.formatValue
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Days before expiry at which we remind, largest first. Each threshold fires once per voucher, even if the phone was
 * off on the exact day, because we compare against the last threshold already notified.
 */
val REMINDER_THRESHOLDS = listOf(30, 7, 1, 0)

/** The threshold a voucher has reached today, or null if it is more than 30 days away / already expired. */
fun reminderThresholdFor(daysLeft: Long): Int? =
    REMINDER_THRESHOLDS.lastOrNull { daysLeft <= it }.takeIf { daysLeft >= 0 }

class ExpiryReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repository = (applicationContext as MesBonsApp).container.repository
        val today = LocalDate.now()
        repository.getAll()
            .filter { it.status(today) == VoucherStatus.ACTIVE }
            .forEach { voucher ->
                val daysLeft = voucher.daysLeft(today) ?: return@forEach
                val threshold = reminderThresholdFor(daysLeft) ?: return@forEach
                val alreadyNotified = voucher.lastReminderDays
                if (alreadyNotified == null || threshold < alreadyNotified) {
                    Notifications.showExpiry(applicationContext, voucher, daysLeft)
                    repository.setLastReminder(voucher.id, threshold)
                }
            }
        return Result.success()
    }
}

object ReminderScheduler {
    private const val WORK_NAME = "expiry-reminders"
    private val RUN_AT: LocalTime = LocalTime.of(9, 0)

    /**
     * Runs the check once a day around 09:00, plus once now. The immediate run catches up on reminders when Samsung's
     * battery optimisation delayed the daily job. Safe to call on every app start: each threshold only fires once.
     */
    fun ensureScheduled(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "$WORK_NAME-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ExpiryReminderWorker>().build(),
        )

        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(RUN_AT)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<ExpiryReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

object Notifications {
    private const val CHANNEL_ID = "expiry"
    const val EXTRA_VOUCHER_ID = "voucherId"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Expiry reminders", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Reminders before a voucher expires" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun showExpiry(context: Context, voucher: Voucher, daysLeft: Long) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return

        val whenText = when (daysLeft) {
            0L -> "expires today"
            1L -> "expires tomorrow"
            else -> "expires in $daysLeft days"
        }
        val openIntent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_VOUCHER_ID, voucher.id)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context, voucher.id.toInt(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${voucher.brand} $whenText")
            .setContentText("${formatValue(voucher, voucher.remainingValue)} left — plan to use it")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(voucher.id.toInt(), notification)
    }
}
