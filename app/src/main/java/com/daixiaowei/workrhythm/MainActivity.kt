package com.daixiaowei.workrhythm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.daixiaowei.workrhythm.data.SleepRecord
import com.daixiaowei.workrhythm.data.UsageEventItem
import com.daixiaowei.workrhythm.notion.NotionClient
import com.daixiaowei.workrhythm.notion.NotionConfig
import com.daixiaowei.workrhythm.notion.NotionConfigStore
import com.daixiaowei.workrhythm.sync.AutoSyncScheduler
import com.daixiaowei.workrhythm.sync.AutoSyncSettings
import com.daixiaowei.workrhythm.sync.SyncStatus
import com.daixiaowei.workrhythm.sync.SyncStatusStore
import com.daixiaowei.workrhythm.ui.screens.HomeScreen
import com.daixiaowei.workrhythm.ui.screens.SettingsScreen
import com.daixiaowei.workrhythm.ui.theme.WorkRhythmTheme
import com.daixiaowei.workrhythm.usage.PhoneUsageReader
import com.daixiaowei.workrhythm.usage.SleepTimeCalculator
import com.daixiaowei.workrhythm.usage.UsageAccessHelper
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private lateinit var usageAccessHelper: UsageAccessHelper
    private lateinit var phoneUsageReader: PhoneUsageReader
    private lateinit var notionConfigStore: NotionConfigStore
    private lateinit var syncStatusStore: SyncStatusStore
    private val notionClient = NotionClient()
    private val sleepTimeCalculator = SleepTimeCalculator()
    private val usageReaderExecutor = Executors.newSingleThreadExecutor()
    private var hasUsageAccess by mutableStateOf(false)
    private var usageEvents by mutableStateOf<List<UsageEventItem>>(emptyList())
    private var totalEventCount by mutableStateOf<Int?>(null)
    private var readMessage by mutableStateOf<String?>(null)
    private var isReading by mutableStateOf(false)
    private var sleepRecord by mutableStateOf<SleepRecord?>(null)
    private var recentSleepRecords by mutableStateOf<List<SleepRecord>>(emptyList())
    private var calculationMessage by mutableStateOf<String?>(null)
    private var isCalculating by mutableStateOf(false)
    private var notionConfig by mutableStateOf(NotionConfig())
    private var syncMessage by mutableStateOf<String?>(null)
    private var isSyncing by mutableStateOf(false)
    private var autoSyncSettings by mutableStateOf(AutoSyncSettings())
    private var syncStatus by mutableStateOf(SyncStatus())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usageAccessHelper = UsageAccessHelper(this)
        phoneUsageReader = PhoneUsageReader(this)
        notionConfigStore = NotionConfigStore(this)
        syncStatusStore = SyncStatusStore(this)
        notionConfig = notionConfigStore.load()
        autoSyncSettings = syncStatusStore.loadSettings()
        syncStatus = syncStatusStore.loadStatus()
        AutoSyncScheduler.apply(this, autoSyncSettings)
        refreshPermissionState()

        setContent {
            WorkRhythmTheme {
                WorkRhythmApp(
                    hasUsageAccess = hasUsageAccess,
                    usageEvents = usageEvents,
                    totalEventCount = totalEventCount,
                    readMessage = readMessage,
                    isReading = isReading,
                    sleepRecord = sleepRecord,
                    recentSleepRecords = recentSleepRecords,
                    calculationMessage = calculationMessage,
                    isCalculating = isCalculating,
                    notionConfig = notionConfig,
                    syncMessage = syncMessage,
                    isSyncing = isSyncing,
                    autoSyncSettings = autoSyncSettings,
                    syncStatus = syncStatus,
                    onOpenUsageSettings = {
                        startActivity(usageAccessHelper.createUsageAccessSettingsIntent())
                    },
                    onReadRecentEvents = ::readRecentUsageEvents,
                    onCalculateToday = ::calculateTodaySleep,
                    onCalculateRecentDays = ::calculateRecentSleepRecords,
                    onSaveNotionConfig = ::saveNotionConfig,
                    onSaveAutoSyncSettings = ::saveAutoSyncSettings,
                    onSyncToNotion = ::syncToNotion,
                    onSyncRecentDaysToNotion = ::syncRecentDaysToNotion
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::usageAccessHelper.isInitialized) refreshPermissionState()
        if (::syncStatusStore.isInitialized) {
            syncStatus = syncStatusStore.loadStatus()
            AutoSyncScheduler.enqueueCatchUpIfNeeded(this, autoSyncSettings)
        }
    }

    private fun refreshPermissionState() {
        hasUsageAccess = usageAccessHelper.hasUsageAccess()
    }

    private fun readRecentUsageEvents() {
        refreshPermissionState()
        if (!hasUsageAccess) {
            readMessage = "请先开启使用情况访问权限"
            totalEventCount = null
            usageEvents = emptyList()
            return
        }

        isReading = true
        readMessage = null
        val endTime = System.currentTimeMillis()
        val startTime = endTime - RECENT_WINDOW_MILLIS

        usageReaderExecutor.execute {
            val result = runCatching { phoneUsageReader.readEvents(startTime, endTime) }
            runOnUiThread {
                isReading = false
                result.onSuccess { events ->
                    val newestFirst = events.sortedByDescending { it.timestamp }
                    totalEventCount = newestFirst.size
                    usageEvents = newestFirst.take(MAX_VISIBLE_EVENTS)
                    readMessage = if (newestFirst.isEmpty()) {
                        "没有读取到使用事件，可能是权限未生效或系统限制"
                    } else {
                        null
                    }
                }.onFailure { error ->
                    totalEventCount = null
                    usageEvents = emptyList()
                    readMessage = "读取失败：${error.message ?: error::class.java.simpleName}"
                }
            }
        }
    }

    private fun calculateTodaySleep() {
        refreshPermissionState()
        if (!hasUsageAccess) {
            calculationMessage = "请先开启使用情况访问权限"
            sleepRecord = null
            recentSleepRecords = emptyList()
            return
        }

        isCalculating = true
        calculationMessage = null
        syncMessage = null
        sleepRecord = null
        recentSleepRecords = emptyList()

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val startTime = today
            .atTime(4, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val endTime = today.plusDays(1)
            .atTime(12, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        usageReaderExecutor.execute {
            val result = runCatching {
                val events = phoneUsageReader.readEvents(startTime, endTime)
                if (events.isEmpty()) null else sleepTimeCalculator.calculate(today, events)
            }
            runOnUiThread {
                isCalculating = false
                result.onSuccess { record ->
                    sleepRecord = record
                    recentSleepRecords = record?.let { listOf(it) }.orEmpty()
                    calculationMessage = if (record == null) "没有读取到使用事件" else null
                }.onFailure { error ->
                    sleepRecord = null
                    recentSleepRecords = emptyList()
                    calculationMessage = "计算失败：${error.message ?: error::class.java.simpleName}"
                }
            }
        }
    }

    private fun calculateRecentSleepRecords() {
        refreshPermissionState()
        if (!hasUsageAccess) {
            calculationMessage = "请先开启使用情况访问权限"
            sleepRecord = null
            recentSleepRecords = emptyList()
            return
        }

        isCalculating = true
        calculationMessage = null
        syncMessage = null
        sleepRecord = null
        recentSleepRecords = emptyList()

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val startTime = today.minusDays((RECENT_SYNC_DAYS - 1).toLong())
            .atTime(4, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val endTime = today.plusDays(1)
            .atTime(12, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        usageReaderExecutor.execute {
            val result = runCatching {
                val events = phoneUsageReader.readEvents(startTime, endTime)
                if (events.isEmpty()) {
                    emptyList()
                } else {
                    (RECENT_SYNC_DAYS - 1 downTo 0)
                        .map { offset -> sleepTimeCalculator.calculateNaturalDay(today.minusDays(offset.toLong()), events) }
                }
            }
            runOnUiThread {
                isCalculating = false
                result.onSuccess { records ->
                    recentSleepRecords = records
                    sleepRecord = records.lastOrNull { it.date == today }
                    calculationMessage = if (records.isEmpty()) {
                        "没有读取到使用事件"
                    } else {
                        "已计算最近 $RECENT_SYNC_DAYS 天作息，缺失项会显示为未找到或无法计算。"
                    }
                }.onFailure { error ->
                    sleepRecord = null
                    recentSleepRecords = emptyList()
                    calculationMessage = "计算失败：${error.message ?: error::class.java.simpleName}"
                }
            }
        }
    }

    private fun saveNotionConfig(config: NotionConfig) {
        notionConfigStore.save(config)
        notionConfig = config
        syncMessage = null
    }

    private fun syncToNotion() {
        val record = sleepRecord
        if (record == null) {
            syncMessage = "请先计算今日作息"
            return
        }
        if (!notionConfig.isComplete) {
            syncMessage = "请先在设置页保存 Notion Token 和 Database ID"
            return
        }

        isSyncing = true
        syncMessage = null
        usageReaderExecutor.execute {
            val result = runCatching { notionClient.syncSleepRecord(notionConfig, record) }
            runOnUiThread {
                isSyncing = false
                result.onSuccess { syncResult ->
                    val message = if (syncResult.updatedExistingRecord) {
                        "同步成功：已更新 ${record.date}"
                    } else {
                        "同步成功：已新建 ${record.date}"
                    } + syncResult.dailyNoteSyncMessage?.let { "；$it" }.orEmpty()
                    syncMessage = message
                    syncStatusStore.saveManualStatus(message, record.date)
                    syncStatus = syncStatusStore.loadStatus()
                }.onFailure { error ->
                    val message = "同步失败：${error.message ?: error::class.java.simpleName}"
                    syncMessage = message
                    syncStatusStore.saveManualStatus(message)
                    syncStatus = syncStatusStore.loadStatus()
                }
            }
        }
    }

    private fun syncRecentDaysToNotion() {
        refreshPermissionState()
        if (!hasUsageAccess) {
            syncMessage = "请先开启使用情况访问权限"
            return
        }
        if (!notionConfig.isComplete) {
            syncMessage = "请先在设置页保存 Notion Token 和 Database ID"
            return
        }

        isSyncing = true
        syncMessage = null

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val startTime = today.minusDays((RECENT_SYNC_DAYS - 1).toLong())
            .atTime(4, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val endTime = today.plusDays(1)
            .atTime(12, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        usageReaderExecutor.execute {
            val result = runCatching {
                val events = phoneUsageReader.readEvents(startTime, endTime)
                if (events.isEmpty()) {
                    emptyList()
                } else {
                    sleepTimeCalculator.calculateRecentNaturalDays(today, RECENT_SYNC_DAYS, events)
                }
            }
            runOnUiThread {
                result.onSuccess { records ->
                    if (records.isEmpty()) {
                        isSyncing = false
                        val message = "同步失败：没有读取到可同步的作息数据"
                        syncMessage = message
                        syncStatusStore.saveManualStatus(message)
                        syncStatus = syncStatusStore.loadStatus()
                    } else {
                        recentSleepRecords = records
                        sleepRecord = records.lastOrNull { it.date == today }
                        syncRecordsToNotion(records)
                    }
                }.onFailure { error ->
                    isSyncing = false
                    val message = "同步失败：${error.message ?: error::class.java.simpleName}"
                    syncMessage = message
                    syncStatusStore.saveManualStatus(message)
                    syncStatus = syncStatusStore.loadStatus()
                }
            }
        }
    }

    private fun syncRecordsToNotion(records: List<SleepRecord>) {
        usageReaderExecutor.execute {
            val result = runCatching {
                val syncResults = notionClient.syncSleepRecords(notionConfig, records)
                records.zip(syncResults)
            }
            runOnUiThread {
                isSyncing = false
                result.onSuccess { synced ->
                    val newestDate = synced.maxOf { it.first.date }
                    val dailyNoteMessages = synced
                        .mapNotNull { it.second.dailyNoteSyncMessage }
                        .distinct()
                        .joinToString("；")
                        .takeIf { it.isNotBlank() }
                    val message = "同步成功：已同步 ${synced.size} 天（${synced.joinToString("、") { it.first.date.toString() }}）" +
                        dailyNoteMessages?.let { "；$it" }.orEmpty()
                    syncMessage = message
                    syncStatusStore.saveManualStatus(message, newestDate)
                    syncStatus = syncStatusStore.loadStatus()
                }.onFailure { error ->
                    val message = "同步失败：${error.message ?: error::class.java.simpleName}"
                    syncMessage = message
                    syncStatusStore.saveManualStatus(message)
                    syncStatus = syncStatusStore.loadStatus()
                }
            }
        }
    }

    private fun saveAutoSyncSettings(settings: AutoSyncSettings) {
        syncStatusStore.saveSettings(settings)
        autoSyncSettings = settings
        AutoSyncScheduler.apply(this, settings)
        syncStatus = syncStatusStore.loadStatus()
    }

    override fun onDestroy() {
        usageReaderExecutor.shutdownNow()
        super.onDestroy()
    }

    private companion object {
        const val RECENT_WINDOW_MILLIS = 24L * 60L * 60L * 1_000L
        const val MAX_VISIBLE_EVENTS = 20
        const val RECENT_SYNC_DAYS = 7
    }
}

private enum class AppDestination { HOME, SETTINGS }

@Composable
private fun WorkRhythmApp(
    hasUsageAccess: Boolean,
    usageEvents: List<UsageEventItem>,
    totalEventCount: Int?,
    readMessage: String?,
    isReading: Boolean,
    sleepRecord: SleepRecord?,
    recentSleepRecords: List<SleepRecord>,
    calculationMessage: String?,
    isCalculating: Boolean,
    notionConfig: NotionConfig,
    syncMessage: String?,
    isSyncing: Boolean,
    autoSyncSettings: AutoSyncSettings,
    syncStatus: SyncStatus,
    onOpenUsageSettings: () -> Unit,
    onReadRecentEvents: () -> Unit,
    onCalculateToday: () -> Unit,
    onCalculateRecentDays: () -> Unit,
    onSaveNotionConfig: (NotionConfig) -> Unit,
    onSaveAutoSyncSettings: (AutoSyncSettings) -> Unit,
    onSyncToNotion: () -> Unit,
    onSyncRecentDaysToNotion: () -> Unit
) {
    var destination by remember { mutableStateOf(AppDestination.HOME) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = destination == AppDestination.HOME,
                    onClick = { destination = AppDestination.HOME },
                    icon = { Text("●") },
                    label = { Text("首页") }
                )
                NavigationBarItem(
                    selected = destination == AppDestination.SETTINGS,
                    onClick = { destination = AppDestination.SETTINGS },
                    icon = { Text("⚙") },
                    label = { Text("设置") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (destination) {
                AppDestination.HOME -> HomeScreen(
                    hasUsageAccess = hasUsageAccess,
                    usageEvents = usageEvents,
                    totalEventCount = totalEventCount,
                    readMessage = readMessage,
                    isReading = isReading,
                    sleepRecord = sleepRecord,
                    recentSleepRecords = recentSleepRecords,
                    calculationMessage = calculationMessage,
                    isCalculating = isCalculating,
                    syncMessage = syncMessage,
                    isSyncing = isSyncing,
                    syncStatus = syncStatus,
                    onOpenUsageSettings = onOpenUsageSettings,
                    onReadRecentEvents = onReadRecentEvents,
                    onCalculateToday = onCalculateToday,
                    onCalculateRecentDays = onCalculateRecentDays,
                    onSyncToNotion = onSyncToNotion,
                    onSyncRecentDaysToNotion = onSyncRecentDaysToNotion
                )
                AppDestination.SETTINGS -> SettingsScreen(
                    config = notionConfig,
                    autoSyncSettings = autoSyncSettings,
                    syncStatus = syncStatus,
                    onSave = onSaveNotionConfig,
                    onSaveAutoSyncSettings = onSaveAutoSyncSettings
                )
            }
        }
    }
}
