package com.daixiaowei.workrhythm.usage

import com.daixiaowei.workrhythm.data.SleepRecord
import com.daixiaowei.workrhythm.data.UsageEventItem
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.round

class SleepTimeCalculator(
    private val zoneId: ZoneId = ZoneId.systemDefault()
) {
    fun calculate(date: LocalDate, events: List<UsageEventItem>): SleepRecord {
        return calculateNaturalDay(date, events)
    }

    fun calculateNaturalDay(date: LocalDate, events: List<UsageEventItem>): SleepRecord {
        val wakeWindowStart = date.atTime(4, 0).atZone(zoneId)
        val wakeWindowEnd = date.atTime(12, 0).atZone(zoneId)
        val sleepWindowStart = date.atTime(20, 0).atZone(zoneId)
        val sleepWindowEnd = date.plusDays(1).atTime(4, 0).atZone(zoneId)
        val nextWakeWindowStart = sleepWindowEnd
        val nextWakeWindowEnd = date.plusDays(1).atTime(12, 0).atZone(zoneId)

        val eventTimes = events.map { event ->
            Instant.ofEpochMilli(event.timestamp).atZone(zoneId)
        }

        val wakeUpTime = eventTimes
            .filter { !it.isBefore(wakeWindowStart) && it.isBefore(wakeWindowEnd) }
            .minOrNull()
        val sleepTime = eventTimes
            .filter { !it.isBefore(sleepWindowStart) && it.isBefore(sleepWindowEnd) }
            .maxOrNull()
        val nextWakeUpTime = eventTimes
            .filter { !it.isBefore(nextWakeWindowStart) && it.isBefore(nextWakeWindowEnd) }
            .minOrNull()

        val sleepHours = if (sleepTime != null && nextWakeUpTime != null) {
            val hours = Duration.between(sleepTime, nextWakeUpTime).toMillis() / 3_600_000.0
            round(hours * 100.0) / 100.0
        } else {
            null
        }

        val hasBothTimes = sleepTime != null && wakeUpTime != null
        val hasAnyTime = sleepTime != null || wakeUpTime != null || sleepHours != null

        return SleepRecord(
            date = date,
            wakeUpTime = wakeUpTime,
            sleepTime = sleepTime,
            sleepHours = sleepHours,
            confidence = if (hasBothTimes) "中" else "低",
            wakeEvidence = "当天 04:00-12:00 之间第一次手机使用事件",
            sleepEvidence = "当天 20:00-次日 04:00 之间最后一次手机使用事件",
            note = when {
                sleepTime != null && nextWakeUpTime != null -> "基于手机使用事件自动估算"
                hasAnyTime -> "数据不完整，后续同步会继续补齐"
                else -> "数据不足，无法估算"
            }
        )
    }

    fun calculateRecentNaturalDays(
        endDate: LocalDate,
        days: Int,
        events: List<UsageEventItem>
    ): List<SleepRecord> {
        if (days <= 0) return emptyList()
        return (days - 1 downTo 0)
            .map { offset -> calculateNaturalDay(endDate.minusDays(offset.toLong()), events) }
            .filter { it.wakeUpTime != null || it.sleepTime != null || it.sleepHours != null }
    }

    fun calculateSleepCycle(date: LocalDate, events: List<UsageEventItem>): SleepRecord {
        val sleepWindowStart = date.minusDays(1).atTime(20, 0).atZone(zoneId)
        val sleepWindowEnd = date.atTime(4, 0).atZone(zoneId)
        val wakeWindowStart = sleepWindowEnd
        val wakeWindowEnd = date.atTime(12, 0).atZone(zoneId)

        val eventTimes = events.map { event ->
            Instant.ofEpochMilli(event.timestamp).atZone(zoneId)
        }

        val sleepTime = eventTimes
            .filter { !it.isBefore(sleepWindowStart) && it.isBefore(sleepWindowEnd) }
            .maxOrNull()
        val wakeUpTime = eventTimes
            .filter { !it.isBefore(wakeWindowStart) && it.isBefore(wakeWindowEnd) }
            .minOrNull()

        val sleepHours = if (sleepTime != null && wakeUpTime != null) {
            val hours = Duration.between(sleepTime, wakeUpTime).toMillis() / 3_600_000.0
            round(hours * 100.0) / 100.0
        } else {
            null
        }

        val hasBothTimes = sleepTime != null && wakeUpTime != null
        val hasAnyTime = sleepTime != null || wakeUpTime != null

        return SleepRecord(
            date = date.minusDays(1),
            wakeUpTime = wakeUpTime,
            sleepTime = sleepTime,
            sleepHours = sleepHours,
            confidence = if (hasBothTimes) "中" else "低",
            wakeEvidence = "04:00-12:00 之间第一次手机使用事件",
            sleepEvidence = "前一天 20:00-当天 04:00 之间最后一次手机使用事件",
            note = when {
                hasBothTimes -> "基于手机使用事件自动估算"
                hasAnyTime -> "数据不完整，仅找到一个时间点"
                else -> "数据不足，无法估算"
            }
        )
    }
}
