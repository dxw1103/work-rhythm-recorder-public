package com.daixiaowei.workrhythm.sync

data class AutoSyncSettings(
    val enabled: Boolean = false,
    val hour: Int = 10,
    val minute: Int = 0
) {
    val displayTime: String
        get() = "%02d:%02d".format(hour, minute)
}
