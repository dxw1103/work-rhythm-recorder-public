package com.daixiaowei.workrhythm.data

import java.time.LocalDate
import java.time.ZonedDateTime

data class SleepRecord(
    val date: LocalDate,
    val wakeUpTime: ZonedDateTime?,
    val sleepTime: ZonedDateTime?,
    val sleepHours: Double?,
    val confidence: String,
    val wakeEvidence: String,
    val sleepEvidence: String,
    val note: String
)
