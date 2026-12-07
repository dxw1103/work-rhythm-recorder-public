package com.daixiaowei.workrhythm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.daixiaowei.workrhythm.notion.NotionConfig
import com.daixiaowei.workrhythm.sync.AutoSyncSettings
import com.daixiaowei.workrhythm.sync.SyncStatus
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    config: NotionConfig,
    autoSyncSettings: AutoSyncSettings,
    syncStatus: SyncStatus,
    onSave: (NotionConfig) -> Unit,
    onSaveAutoSyncSettings: (AutoSyncSettings) -> Unit
) {
    var notionToken by remember(config) { mutableStateOf(config.integrationToken) }
    var databaseId by remember(config) { mutableStateOf(config.databaseId) }
    var dailyNoteDatabaseId by remember(config) { mutableStateOf(config.dailyNoteDatabaseId) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var autoSyncEnabled by remember(autoSyncSettings) { mutableStateOf(autoSyncSettings.enabled) }
    var autoSyncMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("设置", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Notion 手动同步", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = notionToken,
            onValueChange = {
                notionToken = it
                saveMessage = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Notion Integration Token") },
            placeholder = { Text("ntn_... 或 secret_...") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true
        )
        OutlinedTextField(
            value = databaseId,
            onValueChange = {
                databaseId = it
                saveMessage = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Notion Database / Data Source ID") },
            placeholder = { Text("可粘贴 ID 或数据库链接") },
            singleLine = true
        )
        OutlinedTextField(
            value = dailyNoteDatabaseId,
            onValueChange = {
                dailyNoteDatabaseId = it
                saveMessage = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("日常随记 Database / Data Source ID") },
            placeholder = { Text("用于同步到日常随记，可留空关闭") },
            singleLine = true
        )
        Button(
            onClick = {
                if (notionToken.isBlank() || databaseId.isBlank()) {
                    saveMessage = "Token 和 Database ID 均不能为空"
                } else {
                    onSave(
                        NotionConfig(
                            integrationToken = notionToken.trim(),
                            databaseId = databaseId.trim(),
                            dailyNoteDatabaseId = dailyNoteDatabaseId.trim()
                        )
                    )
                    saveMessage = "配置已保存到本机"
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("保存 Notion 配置")
        }
        saveMessage?.let { message ->
            Text(
                text = message,
                color = if (message.startsWith("配置已")) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }
        Text(
            text = "Token 仅保存在本 App 的私有存储中。请确保 Notion Integration 已连接「作息与睡眠记录」和「日常随记」两个数据库，并具有插入/更新内容权限。",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "同步规则：App 写入「作息与睡眠记录」后，会立刻按 Name 日期匹配「日常随记」，并同步起床时间、睡觉时间、睡眠时间(时)。",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("每日自动同步", fontWeight = FontWeight.SemiBold)
                        Text(
                            "固定每天 ${autoSyncSettings.displayTime} 尝试同步",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSyncEnabled,
                        onCheckedChange = { enabled ->
                            autoSyncEnabled = enabled
                            onSaveAutoSyncSettings(autoSyncSettings.copy(enabled = enabled))
                            autoSyncMessage = if (enabled) {
                                "已开启：每天 ${autoSyncSettings.displayTime} 自动同步"
                            } else {
                                "已关闭自动同步"
                            }
                        }
                    )
                }
                Text("自动同步时间：${autoSyncSettings.displayTime}")
                Text("最近一次自动同步：${syncStatus.lastAutoStatus}")
                Text("自动同步时间：${formatStatusTime(syncStatus.lastAutoAt)}")
                autoSyncMessage?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("vivo 后台稳定性提示", fontWeight = FontWeight.SemiBold)
                Text("为了保证自动同步稳定，请在 vivo 系统中设置：")
                Text("1. 允许本 App 自启动")
                Text("2. 允许后台运行")
                Text("3. 关闭电池优化")
                Text("4. 允许后台联网")
                Text("5. 允许通知")
                Text(
                    text = "如果系统过度省电，WorkManager 可能会延迟执行；这不是 App 崩溃，而是系统调度限制。",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun formatStatusTime(time: ZonedDateTime?): String =
    time?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) ?: "尚无记录"
