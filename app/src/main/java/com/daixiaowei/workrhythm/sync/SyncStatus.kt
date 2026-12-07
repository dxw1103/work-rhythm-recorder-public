package com.daixiaowei.workrhythm.sync

import java.time.LocalDate
import java.time.ZonedDateTime

data class SyncStatus(
    val lastManualStatus: String = "尚未手动同步",
    val lastManualAt: ZonedDateTime? = null,
    val lastAutoStatus: String = "尚未自动同步",
    val lastAutoAt: ZonedDateTime? = null,
    val lastSuccessfulDate: LocalDate? = null
) {
    fun isTodaySynced(today: LocalDate = LocalDate.now()): Boolean = lastSuccessfulDate == today
}
