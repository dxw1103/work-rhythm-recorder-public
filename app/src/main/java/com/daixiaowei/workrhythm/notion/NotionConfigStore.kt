package com.daixiaowei.workrhythm.notion

import android.content.Context

class NotionConfigStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun load(): NotionConfig = NotionConfig(
        integrationToken = preferences.getString(KEY_TOKEN, "").orEmpty(),
        databaseId = preferences.getString(KEY_DATABASE_ID, "").orEmpty(),
        dailyNoteDatabaseId = preferences.getString(
            KEY_DAILY_NOTE_DATABASE_ID,
            NotionConfig.DEFAULT_DAILY_NOTE_DATA_SOURCE_ID
        ).orEmpty()
    )

    fun save(config: NotionConfig) {
        preferences.edit()
            .putString(KEY_TOKEN, config.integrationToken.trim())
            .putString(KEY_DATABASE_ID, config.databaseId.trim())
            .putString(KEY_DAILY_NOTE_DATABASE_ID, config.dailyNoteDatabaseId.trim())
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "notion_config"
        const val KEY_TOKEN = "integration_token"
        const val KEY_DATABASE_ID = "database_id"
        const val KEY_DAILY_NOTE_DATABASE_ID = "daily_note_database_id"
    }
}
