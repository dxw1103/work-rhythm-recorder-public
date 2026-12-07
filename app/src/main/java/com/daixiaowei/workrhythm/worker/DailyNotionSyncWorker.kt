package com.daixiaowei.workrhythm.worker

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.daixiaowei.workrhythm.notion.NotionClient
import com.daixiaowei.workrhythm.notion.NotionConfigStore
import com.daixiaowei.workrhythm.sync.SyncStatusStore
import com.daixiaowei.workrhythm.usage.PhoneUsageReader
import com.daixiaowei.workrhythm.usage.SleepTimeCalculator
import com.daixiaowei.workrhythm.usage.UsageAccessHelper
import java.time.LocalDate
import java.time.ZoneId

class DailyNotionSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {

    override fun doWork(): Result {
        val statusStore = SyncStatusStore(applicationContext)
        val message = runCatching {
            syncToday()
        }.fold(
            onSuccess = { it },
            onFailure = { error -> "自动同步失败：${error.message ?: error::class.java.simpleName}" }
        )

        return if (message.startsWith("自动同步成功")) {
            Result.success()
        } else {
            statusStore.saveAutoStatus(message)
            Result.success()
        }
    }

    private fun syncToday(): String {
        val usageAccessHelper = UsageAccessHelper(applicationContext)
        if (!usageAccessHelper.hasUsageAccess()) {
            throw IllegalStateException("请先开启使用情况访问权限")
        }

        val notionConfig = NotionConfigStore(applicationContext).load()
        if (!notionConfig.isComplete) {
            throw IllegalStateException("请先在设置页保存 Notion Token 和 Database ID")
        }

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val startTime = today.minusDays((RECENT_SYNC_DAYS - 1).toLong())
            .atTime(4, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val endTime = today.plusDays(1)
            .atTime(12, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        val events = PhoneUsageReader(applicationContext).readEvents(startTime, endTime)
        if (events.isEmpty()) {
            throw IllegalStateException("没有读取到使用事件")
        }

        val records = SleepTimeCalculator(zoneId).calculateRecentNaturalDays(today, RECENT_SYNC_DAYS, events)
        if (records.isEmpty()) {
            throw IllegalStateException("计算结果数据不足，未自动同步")
        }

        val notionClient = NotionClient()
        val syncResults = notionClient.syncSleepRecords(notionConfig, records)
        val dailyNoteMessages = syncResults
            .mapNotNull { it.dailyNoteSyncMessage }
            .distinct()
            .joinToString("；")
            .takeIf { it.isNotBlank() }
        val dailyNoteSuffix = dailyNoteMessages?.let { "；$it" }.orEmpty()
        val newestDate = records.maxOf { it.date }
        val message = "自动同步成功：已同步 ${records.size} 天（${records.joinToString("、") { it.date.toString() }}）$dailyNoteSuffix"
        SyncStatusStore(applicationContext).saveAutoStatus(message, newestDate)
        return message
    }

    private companion object {
        const val RECENT_SYNC_DAYS = 7
    }
}
