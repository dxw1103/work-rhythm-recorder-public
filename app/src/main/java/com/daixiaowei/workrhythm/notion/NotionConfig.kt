package com.daixiaowei.workrhythm.notion

data class NotionConfig(
    val integrationToken: String = "",
    val databaseId: String = "",
    val dailyNoteDatabaseId: String = ""
) {
    val isComplete: Boolean
        get() = integrationToken.isNotBlank() && databaseId.isNotBlank()

    val isDailyNoteSyncEnabled: Boolean
        get() = integrationToken.isNotBlank() && dailyNoteDatabaseId.isNotBlank()

}
