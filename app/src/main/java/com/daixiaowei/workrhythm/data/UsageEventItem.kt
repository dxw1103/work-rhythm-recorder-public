package com.daixiaowei.workrhythm.data

data class UsageEventItem(
    val timestamp: Long,
    val formattedTime: String,
    val packageName: String,
    val eventType: Int
)
