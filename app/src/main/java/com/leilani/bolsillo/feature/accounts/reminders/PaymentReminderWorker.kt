package com.leilani.bolsillo.feature.accounts.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.leilani.bolsillo.MainActivity
import com.leilani.bolsillo.R
import com.leilani.bolsillo.core.money.Money
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.core.time.MEXICO_CITY
import com.leilani.bolsillo.feature.accounts.domain.LoanDirection
import com.leilani.bolsillo.feature.accounts.domain.LoanRepository
import com.leilani.bolsillo.feature.accounts.domain.LoanStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Corre una vez al día (~9:00 CDMX) y avisa de las cuotas que vencen mañana.
 */
@HiltWorker
class PaymentReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val loans: LoanRepository,
    private val clock: AppClock,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val tomorrow = clock.today().plusDays(1)
        val due = loans.observeOverviews(clock.today()).first()
            .filter { it.loan.status == LoanStatus.ACTIVE && it.nextDueDate == tomorrow }
        if (due.isEmpty() || !canNotify()) return Result.success()
        ensureChannel(applicationContext)
        due.forEach { o ->
            val amount = Money.format(o.nextInstallment?.totalCents ?: o.state.balanceCents)
            val text = if (o.loan.direction == LoanDirection.LENT) {
                applicationContext.getString(R.string.reminder_lent, o.loan.personName, amount)
            } else {
                applicationContext.getString(R.string.reminder_borrowed, o.loan.personName, amount)
            }
            val open = PendingIntent.getActivity(
                applicationContext, 0,
                Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(applicationContext.getString(R.string.reminder_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_BASE + o.loan.id.toInt(), n)
        }
        return Result.success()
    }

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val CHANNEL_ID = "recordatorios_pagos"
        private const val WORK_NAME = "recordatorio_pagos_diario"
        private const val NOTIFICATION_BASE = 10_000

        fun ensureChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        /** Programa la revisión diaria a las 9:00 (hora de CDMX). Idempotente. */
        fun schedule(context: Context) {
            val now = LocalDateTime.now(MEXICO_CITY)
            var next = now.toLocalDate().atTime(LocalTime.of(9, 0))
            if (!next.isAfter(now)) next = next.plusDays(1)
            val request = PeriodicWorkRequestBuilder<PaymentReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
