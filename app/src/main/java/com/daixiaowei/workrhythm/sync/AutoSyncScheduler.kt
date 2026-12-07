package com.daixiaowei.workrhythm.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.daixiaowei.workrhythm.worker.DailyNotionSyncWorker
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object AutoSyncScheduler {
    const val UNIQUE_WORK_NAME = "daily_notion_sleep_sync"
    private const val CATCH_UP_WORK_NAME = "daily_notion_sleep_sync_catch_up"

    fun apply(context: Context, settings: AutoSyncSettings) {
        if (settings.enabled) {
            schedule(context, settings)
            enqueueCatchUpIfNeeded(context, settings)
        } else {
            cancel(context)
        }
    }

    fun schedule(context: Context, settings: AutoSyncSettings = AutoSyncSettings(enabled = true)) {
        val delayMillis = initialDelayMillis(settings.hour, settings.minute)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequest.Builder(DailyNotionSyncWorker::class.java, 1, TimeUnit.DAYS)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .addTag(UNIQUE_WORK_NAME)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun enqueueCatchUpIfNeeded(context: Context, settings: AutoSyncSettings) {
        if (!settings.enabled) return

        val now = ZonedDateTime.now()
        val targetToday = LocalDate.now(now.zone)
            .atTime(LocalTime.of(settings.hour, settings.minute))
            .atZone(now.zone)
        if (now.isBefore(targetToday)) return

        val status = SyncStatusStore(context).loadStatus()
        if (status.lastSuccessfulDate == LocalDate.now(now.zone)) return

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequest.Builder(DailyNotionSyncWorker::class.java)
            .setConstraints(constraints)
            .addTag(CATCH_UP_WORK_NAME)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            CATCH_UP_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(CATCH_UP_WORK_NAME)
    }

    private fun initialDelayMillis(hour: Int, minute: Int): Long {
        val now = ZonedDateTime.now()
        val targetTime = LocalTime.of(hour, minute)
        val targetToday = LocalDate.now(now.zone).atTime(targetTime).atZone(now.zone)
        val nextTarget = if (targetToday.isAfter(now)) targetToday else targetToday.plusDays(1)
        return Duration.between(now, nextTarget).toMillis().coerceAtLeast(0)
    }
}
