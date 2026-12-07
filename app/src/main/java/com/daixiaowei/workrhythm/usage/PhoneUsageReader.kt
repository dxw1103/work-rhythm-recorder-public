package com.daixiaowei.workrhythm.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.daixiaowei.workrhythm.data.UsageEventItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class PhoneUsageReader(context: Context) {
    private val usageStatsManager =
        context.applicationContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    @Suppress("DEPRECATION")
    fun readEvents(startTimeMillis: Long, endTimeMillis: Long): List<UsageEventItem> {
        require(startTimeMillis <= endTimeMillis) { "开始时间不能晚于结束时间" }

        val usageEvents = usageStatsManager.queryEvents(startTimeMillis, endTimeMillis)
        val event = UsageEvents.Event()
        val result = mutableListOf<UsageEventItem>()

        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            ) {
                result += UsageEventItem(
                    timestamp = event.timeStamp,
                    formattedTime = TIME_FORMATTER.format(
                        Instant.ofEpochMilli(event.timeStamp).atZone(ZoneId.systemDefault())
                    ),
                    packageName = event.packageName.orEmpty(),
                    eventType = event.eventType
                )
            }
        }

        return result
    }

    private companion object {
        val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}
