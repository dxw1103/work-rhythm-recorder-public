package com.daixiaowei.workrhythm.sync

import android.content.Context
import java.time.LocalDate
import java.time.ZonedDateTime

class SyncStatusStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun loadSettings(): AutoSyncSettings = AutoSyncSettings(
        enabled = preferences.getBoolean(KEY_AUTO_ENABLED, false),
        hour = DEFAULT_HOUR,
        minute = DEFAULT_MINUTE
    )

    fun saveSettings(settings: AutoSyncSettings) {
        preferences.edit()
            .putBoolean(KEY_AUTO_ENABLED, settings.enabled)
            .putInt(KEY_AUTO_HOUR, DEFAULT_HOUR)
            .putInt(KEY_AUTO_MINUTE, DEFAULT_MINUTE)
            .apply()
    }

    fun loadStatus(): SyncStatus = SyncStatus(
        lastManualStatus = preferences.getString(KEY_LAST_MANUAL_STATUS, "尚未手动同步").orEmpty(),
        lastManualAt = preferences.getString(KEY_LAST_MANUAL_AT, null)?.parseZonedDateTimeOrNull(),
        lastAutoStatus = preferences.getString(KEY_LAST_AUTO_STATUS, "尚未自动同步").orEmpty(),
        lastAutoAt = preferences.getString(KEY_LAST_AUTO_AT, null)?.parseZonedDateTimeOrNull(),
        lastSuccessfulDate = preferences.getString(KEY_LAST_SUCCESSFUL_DATE, null)?.parseLocalDateOrNull()
    )

    fun saveManualStatus(message: String, successfulDate: LocalDate? = null) {
        val editor = preferences.edit()
            .putString(KEY_LAST_MANUAL_STATUS, message)
            .putString(KEY_LAST_MANUAL_AT, ZonedDateTime.now().toString())
        successfulDate?.let { editor.putString(KEY_LAST_SUCCESSFUL_DATE, it.toString()) }
        editor.apply()
    }

    fun saveAutoStatus(message: String, successfulDate: LocalDate? = null) {
        val editor = preferences.edit()
            .putString(KEY_LAST_AUTO_STATUS, message)
            .putString(KEY_LAST_AUTO_AT, ZonedDateTime.now().toString())
        successfulDate?.let { editor.putString(KEY_LAST_SUCCESSFUL_DATE, it.toString()) }
        editor.apply()
    }

    private fun String.parseZonedDateTimeOrNull(): ZonedDateTime? =
        runCatching { ZonedDateTime.parse(this) }.getOrNull()

    private fun String.parseLocalDateOrNull(): LocalDate? =
        runCatching { LocalDate.parse(this) }.getOrNull()

    private companion object {
        const val PREFERENCES_NAME = "sync_status"
        const val KEY_AUTO_ENABLED = "auto_enabled"
        const val KEY_AUTO_HOUR = "auto_hour"
        const val KEY_AUTO_MINUTE = "auto_minute"
        const val KEY_LAST_MANUAL_STATUS = "last_manual_status"
        const val KEY_LAST_MANUAL_AT = "last_manual_at"
        const val KEY_LAST_AUTO_STATUS = "last_auto_status"
        const val KEY_LAST_AUTO_AT = "last_auto_at"
        const val KEY_LAST_SUCCESSFUL_DATE = "last_successful_date"
        const val DEFAULT_HOUR = 10
        const val DEFAULT_MINUTE = 0
    }
}
