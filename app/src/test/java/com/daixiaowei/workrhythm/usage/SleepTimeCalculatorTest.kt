package com.daixiaowei.workrhythm.usage

import com.daixiaowei.workrhythm.data.UsageEventItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepTimeCalculatorTest {
    private val zoneId = ZoneId.of("Asia/Shanghai")
    private val calculator = SleepTimeCalculator(zoneId)
    private val date = LocalDate.of(2026, 6, 22)

    @Test
    fun `calculates one natural day`() {
        val record = calculator.calculate(
            date,
            listOf(
                eventAt(2026, 6, 22, 6, 48),
                eventAt(2026, 6, 22, 8, 20),
                eventAt(2026, 6, 22, 23, 50),
                eventAt(2026, 6, 23, 0, 37),
                eventAt(2026, 6, 23, 6, 48)
            )
        )

        assertEquals("00:37", record.sleepTime?.toLocalTime().toString())
        assertEquals("06:48", record.wakeUpTime?.toLocalTime().toString())
        assertEquals(LocalDate.of(2026, 6, 22), record.date)
        assertEquals(6.18, record.sleepHours ?: 0.0, 0.001)
        assertEquals("中", record.confidence)
    }

    @Test
    fun `keeps legacy sleep cycle calculation available`() {
        val record = calculator.calculateSleepCycle(
            date,
            listOf(
                eventAt(2026, 6, 21, 22, 10),
                eventAt(2026, 6, 22, 0, 37),
                eventAt(2026, 6, 22, 6, 48),
                eventAt(2026, 6, 22, 8, 20)
            )
        )

        assertEquals(LocalDate.of(2026, 6, 21), record.date)
        assertEquals("00:37", record.sleepTime?.toLocalTime().toString())
        assertEquals("06:48", record.wakeUpTime?.toLocalTime().toString())
        assertEquals(6.18, record.sleepHours ?: 0.0, 0.001)
    }

    @Test
    fun `calculates recent natural days`() {
        val records = calculator.calculateRecentNaturalDays(
            LocalDate.of(2026, 6, 23),
            2,
            listOf(
                eventAt(2026, 6, 22, 8, 10),
                eventAt(2026, 6, 23, 0, 12),
                eventAt(2026, 6, 23, 7, 39)
            )
        )

        assertEquals(listOf(LocalDate.of(2026, 6, 22), LocalDate.of(2026, 6, 23)), records.map { it.date })
        assertEquals("00:12", records[0].sleepTime?.toLocalTime().toString())
        assertEquals(7.45, records[0].sleepHours ?: 0.0, 0.001)
        assertEquals("07:39", records[1].wakeUpTime?.toLocalTime().toString())
    }

    @Test
    fun `returns low confidence when only wake time exists`() {
        val record = calculator.calculate(date, listOf(eventAt(2026, 6, 22, 7, 15)))

        assertNull(record.sleepTime)
        assertEquals("07:15", record.wakeUpTime?.toLocalTime().toString())
        assertNull(record.sleepHours)
        assertEquals("低", record.confidence)
    }

    @Test
    fun `returns insufficient data when both times are missing`() {
        val record = calculator.calculate(date, emptyList())

        assertNull(record.sleepTime)
        assertNull(record.wakeUpTime)
        assertNull(record.sleepHours)
        assertEquals("低", record.confidence)
        assertEquals("数据不足，无法估算", record.note)
    }

    private fun eventAt(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int
    ): UsageEventItem {
        val time = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zoneId)
        return UsageEventItem(
            timestamp = time.toInstant().toEpochMilli(),
            formattedTime = time.toString(),
            packageName = "test.package",
            eventType = 1
        )
    }
}
