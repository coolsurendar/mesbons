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
import fr.personal.mesbons.data.Receipt
import fr.personal.mesbons.data.Voucher
import fr.personal.mesbons.data.VoucherStatus
import fr.personal.mesbons.ui.common.DISPLAY_DATE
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

/** Receipts: remind 30 and 7 days before the warranty ends, and 3 days before / on the last return day. */
val WARRANTY_THRESHOLDS = listOf(30, 7)
val RETURN_THRESHOLDS = listOf(3, 0)

/** The threshold reached today, or null if the date is further away than the first one / already past. */
fun reminderThresholdFor(daysLeft: Long, thresholds: List<Int> = REMINDER_THRESHOLDS): Int? =
    thresholds.lastOrNull { daysLeft <= it }.takeIf { daysLeft >= 0 }

/** True when [threshold] hasn't been notified yet (each one fires once, smaller ones after larger ones). */
private fun isNew(threshold: Int, alreadyNotified: Int?) = alreadyNotified == null || threshold < alreadyNotified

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
                if (isNew(threshold, alreadyNotified)) {
                    Notifications.showExpiry(applicationContext, voucher, daysLeft)
                    repository.setLastReminder(voucher.id, threshold)
                }
            }
        checkReceipts(today)
        return Result.success()
    }

    private suspend fun checkReceipts(today: LocalDate) {
        val receipts = (applicationContext as MesBonsApp).container.receipts
        receipts.getAll().filter { !it.archived }.forEach { receipt ->
            receipt.returnDaysLeft(today)?.let { days ->
                val threshold = reminderThresholdFor(days, RETURN_THRESHOLDS)
                if (threshold != null && isNew(threshold, receipt.lastReturnReminderDays)) {
                    Notifications.showReturn(applicationContext, receipt, days)
                    receipts.setReturnReminder(receipt.id, threshold)
                }
            }
            receipt.warrantyDaysLeft(today)?.let { days ->
                val threshold = reminderThresholdFor(days, WARRANTY_THRESHOLDS)
                if (threshold != null && isNew(threshold, receipt.lastWarrantyReminderDays)) {
                    Notifications.showWarranty(applicationContext, receipt, days)
                    receipts.setWarrantyReminder(receipt.id, threshold)
                }
            }
        }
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
    const val EXTRA_RECEIPT_ID = "receiptId"

    /** Receipt notification ids live above voucher ids so they never collide. */
    private const val RECEIPT_ID_BASE = 1_000_000

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Vouchers about to expire, warranties ending, return deadlines" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun showExpiry(context: Context, voucher: Voucher, daysLeft: Long) {
        val whenText = when (daysLeft) {
            0L -> "expires today"
            1L -> "expires tomorrow"
            else -> "expires in $daysLeft days"
        }
        post(
            context, voucher.id.toInt(), EXTRA_VOUCHER_ID, voucher.id,
            title = "${voucher.brand} $whenText",
            text = "${formatValue(voucher, voucher.remainingValue)} left — plan to use it",
        )
    }

    fun showReturn(context: Context, receipt: Receipt, daysLeft: Long) {
        post(
            context, RECEIPT_ID_BASE + receipt.id.toInt() * 2 + 1, EXTRA_RECEIPT_ID, receipt.id,
            title = if (daysLeft == 0L) "Last day to return ${receipt.title()}" else "$daysLeft days left to return ${receipt.title()}",
            text = "Still happy with it? After that, ${receipt.store.ifBlank { "the store" }} may not take it back.",
        )
    }

    fun showWarranty(context: Context, receipt: Receipt, daysLeft: Long) {
        post(
            context, RECEIPT_ID_BASE + receipt.id.toInt() * 2, EXTRA_RECEIPT_ID, receipt.id,
            title = "Warranty on ${receipt.title()} ends in $daysLeft days",
            text = "Check it still works properly — repairs are free until ${receipt.warrantyEnd?.format(DISPLAY_DATE)}.",
        )
    }

    private fun post(context: Context, notificationId: Int, extraKey: String, targetId: Long, title: String, text: String) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val openIntent = Intent(context, MainActivity::class.java)
            .putExtra(extraKey, targetId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context, notificationId, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
