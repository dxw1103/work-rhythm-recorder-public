package com.daixiaowei.workrhythm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daixiaowei.workrhythm.data.SleepRecord
import com.daixiaowei.workrhythm.data.UsageEventItem
import com.daixiaowei.workrhythm.sync.SyncStatus
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    hasUsageAccess: Boolean,
    usageEvents: List<UsageEventItem>,
    totalEventCount: Int?,
    readMessage: String?,
    isReading: Boolean,
    sleepRecord: SleepRecord?,
    recentSleepRecords: List<SleepRecord>,
    calculationMessage: String?,
    isCalculating: Boolean,
    syncMessage: String?,
    isSyncing: Boolean,
    syncStatus: SyncStatus,
    onOpenUsageSettings: () -> Unit,
    onReadRecentEvents: () -> Unit,
    onCalculateToday: () -> Unit,
    onCalculateRecentDays: () -> Unit,
    onSyncToNotion: () -> Unit,
    onSyncRecentDaysToNotion: () -> Unit
) {
    val isBusy = isReading || isCalculating || isSyncing

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            Text(
                text = "作息记录器",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            Text(
                text = "通过手机使用事件，自动推算每天的起床与入睡时间。",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            PermissionCard(
                hasUsageAccess = hasUsageAccess,
                onOpenUsageSettings = onOpenUsageSettings
            )
        }
        item { SyncStatusCard(syncStatus) }
        item {
            ActionButton(
                text = "测试读取最近 24 小时使用事件",
                loading = isReading,
                enabled = !isBusy,
                onClick = onReadRecentEvents
            )
        }
        totalEventCount?.let { count ->
            item {
                Text(
                    text = "最近 24 小时共读取到 $count 条使用事件。",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        readMessage?.let { message -> item { ErrorText(message) } }

        item {
            ActionButton(
                text = "计算今日作息",
                loading = isCalculating,
                enabled = !isBusy,
                onClick = onCalculateToday
            )
        }
        item {
            ActionButton(
                text = "计算最近 7 天作息",
                loading = isCalculating,
                enabled = !isBusy,
                onClick = onCalculateRecentDays
            )
        }
        calculationMessage?.let { message -> item { ErrorText(message) } }
        if (recentSleepRecords.size > 1) {
            item { RecentSleepRecordsCard(recentSleepRecords) }
        } else {
            sleepRecord?.let { record -> item { SleepRecordCard(record) } }
        }
        item {
            ActionButton(
                text = "同步当前记录到 Notion",
                loading = isSyncing,
                enabled = !isBusy && sleepRecord != null,
                onClick = onSyncToNotion
            )
        }
        item {
            ActionButton(
                text = "同步最近 7 天到 Notion",
                loading = isSyncing,
                enabled = !isBusy,
                onClick = onSyncRecentDaysToNotion
            )
        }
        if (sleepRecord == null) {
            item {
                Text(
                    text = "如需只同步当前卡片，请先计算今日作息；也可以直接同步最近 7 天。",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        syncMessage?.let { message ->
            item {
                Text(
                    text = message,
                    color = if (message.startsWith("同步成功")) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }

        if (usageEvents.isNotEmpty()) {
            item { Text("最新 20 条", style = MaterialTheme.typography.titleMedium) }
            itemsIndexed(
                items = usageEvents,
                key = { index, event -> "${event.timestamp}-${event.packageName}-$index" }
            ) { _, event ->
                UsageEventRow(event)
                HorizontalDivider()
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun RecentSleepRecordsCard(records: List<SleepRecord>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("最近 7 天作息明细", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "按自然日展示：当天早上起床时间、当天晚上到次日凌晨的睡觉时间，以及这一晚到次日早晨的睡眠时长。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            records.forEachIndexed { index, record ->
                SleepRecordSummaryRow(record)
                if (index != records.lastIndex) HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SleepRecordSummaryRow(record: SleepRecord) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(record.date.toString(), fontWeight = FontWeight.SemiBold)
            Surface(
                color = confidenceBackground(record),
                shape = MaterialTheme.shapes.large
            ) {
                Text(
                    text = record.confidence,
                    color = confidenceForeground(record),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompactRecordField("起床", formatClock(record.wakeUpTime), Modifier.weight(1f))
            CompactRecordField("睡觉", formatClock(record.sleepTime), Modifier.weight(1f))
            CompactRecordField(
                "睡眠",
                record.sleepHours?.let { String.format(Locale.US, "%.2f 小时", it) } ?: "无法计算",
                Modifier.weight(1f)
            )
        }
        if (record.note.isNotBlank()) {
            Text(
                text = record.note,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompactRecordField(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SyncStatusCard(syncStatus: SyncStatus) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("同步状态", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            RecordField("今天是否已同步", if (syncStatus.isTodaySynced()) "已同步" else "尚未同步")
            CompactStatusField("最近一次手动同步", syncStatus.lastManualStatus)
            RecordField("手动同步时间", formatStatusTime(syncStatus.lastManualAt))
            CompactStatusField("最近一次自动同步", syncStatus.lastAutoStatus)
            RecordField("自动同步时间", formatStatusTime(syncStatus.lastAutoAt))
        }
    }
}

@Composable
private fun PermissionCard(
    hasUsageAccess: Boolean,
    onOpenUsageSettings: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("使用情况访问权限", fontWeight = FontWeight.SemiBold)
                PermissionBadge(isGranted = hasUsageAccess)
            }
            Text(
                text = if (hasUsageAccess) {
                    "已具备读取 App 前台使用事件的条件。"
                } else {
                    "请在系统页面中找到「作息记录器」并开启访问权限。"
                }
            )
            if (!hasUsageAccess) {
                Button(onClick = onOpenUsageSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("前往开启权限")
                }
            }
        }
    }
}

@Composable
private fun ActionButton(
    text: String,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
        } else {
            Text(text)
        }
    }
}

@Composable
private fun SleepRecordCard(record: SleepRecord) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("今日作息估算", style = MaterialTheme.typography.titleLarge)
            RecordField("日期", record.date.toString())
            RecordField("昨晚睡觉时间", formatTime(record.sleepTime))
            RecordField("今天起床时间", formatTime(record.wakeUpTime))
            RecordField(
                "估算睡眠时长",
                record.sleepHours?.let { String.format(Locale.US, "%.2f 小时", it) } ?: "无法计算"
            )
            RecordField("可信度", record.confidence)
            RecordField("起床依据", record.wakeEvidence)
            RecordField("睡觉依据", record.sleepEvidence)
            RecordField("备注", record.note)
        }
    }
}

@Composable
private fun RecordField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun CompactStatusField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ErrorText(message: String) {
    Text(text = message, color = MaterialTheme.colorScheme.error)
}

private fun formatTime(time: ZonedDateTime?): String =
    time?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) ?: "未找到"

private fun formatClock(time: ZonedDateTime?): String =
    time?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "未找到"

private fun formatStatusTime(time: ZonedDateTime?): String =
    time?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) ?: "尚无记录"

private fun confidenceBackground(record: SleepRecord): Color = when {
    record.sleepTime != null && record.wakeUpTime != null && record.sleepHours != null -> Color(0xFFDDF5E5)
    record.sleepTime != null || record.wakeUpTime != null || record.sleepHours != null -> Color(0xFFFFF3CD)
    else -> Color(0xFFFFE5E0)
}

private fun confidenceForeground(record: SleepRecord): Color = when {
    record.sleepTime != null && record.wakeUpTime != null && record.sleepHours != null -> Color(0xFF146C3A)
    record.sleepTime != null || record.wakeUpTime != null || record.sleepHours != null -> Color(0xFF7A4D00)
    else -> Color(0xFF9B2C20)
}

@Composable
private fun UsageEventRow(event: UsageEventItem) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(event.formattedTime, fontWeight = FontWeight.Medium)
        Text(event.packageName, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = eventTypeName(event.eventType),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

private fun eventTypeName(eventType: Int): String = when (eventType) {
    android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> "ACTIVITY_RESUMED"
    else -> "MOVE_TO_FOREGROUND ($eventType)"
}

@Composable
private fun PermissionBadge(isGranted: Boolean) {
    val background = if (isGranted) Color(0xFFDDF5E5) else Color(0xFFFFE5E0)
    val foreground = if (isGranted) Color(0xFF146C3A) else Color(0xFF9B2C20)
    Surface(color = background, shape = MaterialTheme.shapes.large) {
        Text(
            text = if (isGranted) "已开启" else "未开启",
            color = foreground,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
