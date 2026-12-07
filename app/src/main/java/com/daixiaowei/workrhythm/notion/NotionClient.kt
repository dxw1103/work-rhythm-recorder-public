package com.daixiaowei.workrhythm.notion

import com.daixiaowei.workrhythm.data.SleepRecord
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.min

private object NotionRequestGate {
    var lastRequestAtMillis: Long = 0L
}

class NotionClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    fun syncSleepRecord(config: NotionConfig, record: SleepRecord): SyncResult {
        require(config.isComplete) { "请先在设置页保存 Notion Token 和 Database ID" }

        return syncSleepRecords(config, listOf(record)).single()
    }

    /** Syncs a batch while resolving and validating each data source only once. */
    fun syncSleepRecords(config: NotionConfig, records: List<SleepRecord>): List<SyncResult> {
        require(config.isComplete) { "请先在设置页保存 Notion Token 和 Database ID" }
        if (records.isEmpty()) return emptyList()

        val token = config.integrationToken
        val dataSourceId = resolveDataSourceId(token, normalizeDatabaseId(config.databaseId))
        validateSchema(token, dataSourceId)
        val dailyNoteDataSourceId = if (config.isDailyNoteSyncEnabled) {
            resolveDataSourceId(token, normalizeDatabaseId(config.dailyNoteDatabaseId)).also {
                validateSchema(token, it)
            }
        } else {
            null
        }

        return records.map { record ->
            syncSleepRecordResolved(config, record, dataSourceId, dailyNoteDataSourceId)
        }
    }

    private fun syncSleepRecordResolved(
        config: NotionConfig,
        record: SleepRecord,
        dataSourceId: String,
        dailyNoteDataSourceId: String?
    ): SyncResult {
        val token = config.integrationToken

        val title = record.date.toString()
        val candidateTitles = buildCandidateTitles(record, title)
        val existingPageId = candidateTitles.firstNotNullOfOrNull { candidateTitle ->
            findPageByTitle(token, dataSourceId, candidateTitle)
        }
        val properties = buildProperties(record, title)

        val response = if (existingPageId == null) {
            createPage(token, dataSourceId, properties)
        } else {
            updatePage(token, existingPageId, properties)
        }

        val dailyNoteSyncMessage = if (dailyNoteDataSourceId != null) {
            syncDailyNote(config, record, dailyNoteDataSourceId)
        } else {
            null
        }

        return SyncResult(
            pageUrl = response.optString("url"),
            updatedExistingRecord = existingPageId != null,
            dailyNoteSyncMessage = dailyNoteSyncMessage
        )
    }

    private fun syncDailyNote(config: NotionConfig, record: SleepRecord, dataSourceId: String): String {
        return runCatching {
            val existingPageId = buildDailyNoteCandidateTitles(record.date)
                .firstNotNullOfOrNull { title ->
                    findPageByTitle(config.integrationToken, dataSourceId, title)
                }
                ?: return "日常随记未找到 ${record.date} 对应记录"

            updatePage(
                token = config.integrationToken,
                pageId = existingPageId,
                properties = buildDailyNoteProperties(record)
            )
            "日常随记已同步 ${record.date}"
        }.getOrElse { error ->
            "日常随记同步失败：${error.message ?: error::class.java.simpleName}"
        }
    }

    private fun resolveDataSourceId(token: String, databaseId: String): String {
        val candidates = mutableListOf<String>()
        runCatching {
            executeJson(
                Request.Builder()
                    .url("$API_BASE/databases/$databaseId")
                    .notionHeaders(token)
                    .get()
                    .build()
            )
        }.getOrNull()
            ?.optJSONArray("data_sources")
            ?.let { dataSources ->
                repeat(dataSources.length()) { index ->
                    candidates += dataSources.getJSONObject(index).getString("id")
                }
            }

        // Notion 界面有时复制的是 Data Source ID，而非容器 Database ID。
        // 将用户输入本身也作为候选，同时兼容两种 ID。
        candidates += databaseId

        val fetchResults = candidates.distinct().map { candidate ->
            candidate to runCatching { fetchDataSource(token, candidate) }
        }
        val fetchedSources = fetchResults.mapNotNull { (candidate, result) ->
            result.getOrNull()?.let { candidate to it }
        }
        val matchingSources = fetchedSources
            .filter { (_, dataSource) -> schemaMatches(dataSource) }
            .map { (candidate, _) -> candidate }
        if (matchingSources.isNotEmpty()) return matchingSources.first()

        // A configured Data Source ID is already an explicit target. If its
        // metadata was readable but the schema check could not classify it,
        // let validateSchema() report the exact missing/type-mismatch field.
        if (fetchedSources.size == 1) return fetchedSources.single().first

        val fetchErrors = fetchResults.mapNotNull { (candidate, result) ->
            result.exceptionOrNull()?.let { "$candidate: ${it.message ?: it::class.java.simpleName}" }
        }
        throw IOException(
            "无法找到包含指定四个字段的数据源，请检查 Database/Data Source ID 和 Integration 授权" +
                fetchErrors.takeIf { it.isNotEmpty() }?.let { "（${it.joinToString("；") }）" }.orEmpty()
        )
    }

    private fun validateSchema(token: String, dataSourceId: String) {
        val properties = propertyTypes(fetchDataSource(token, dataSourceId))
        EXPECTED_PROPERTIES.forEach { (name, type) ->
            val actual = properties[name]
            if (actual != type) {
                throw IOException("字段「$name」不存在或类型不是 $type，App 不会自动修改数据库")
            }
        }
    }

    private fun fetchDataSource(token: String, dataSourceId: String): JSONObject =
        executeJson(
            Request.Builder()
                .url("$API_BASE/data_sources/$dataSourceId")
                .notionHeaders(token)
                .get()
                .build()
        )

    private fun schemaMatches(dataSource: JSONObject): Boolean =
        propertyTypes(dataSource).let { properties ->
            EXPECTED_PROPERTIES.all { (name, type) -> properties[name] == type }
        }

    /**
     * Notion's data source endpoint has returned properties in two shapes:
     * older responses use an object keyed by property name, while the newer
     * API returns an array of {name, type, ...} descriptors.
     */
    private fun propertyTypes(dataSource: JSONObject): Map<String, String> {
        val rawProperties = dataSource.opt("properties")
        return when (rawProperties) {
            is JSONObject -> buildMap {
                val keys = rawProperties.keys()
                while (keys.hasNext()) {
                    val name = keys.next()
                    val type = rawProperties.optJSONObject(name)?.optString("type")
                    if (!type.isNullOrBlank()) put(name, type)
                }
            }
            is JSONArray -> buildMap {
                repeat(rawProperties.length()) { index ->
                    val property = rawProperties.optJSONObject(index) ?: return@repeat
                    val name = property.optString("name")
                    val type = property.optString("type")
                    if (name.isNotBlank() && type.isNotBlank()) put(name, type)
                }
            }
            else -> emptyMap()
        }
    }

    private fun findPageByTitle(token: String, dataSourceId: String, title: String): String? {
        val filter = JSONObject()
            .put("property", PROPERTY_NAME)
            .put("title", JSONObject().put("equals", title))
        val body = JSONObject()
            .put("filter", filter)
            .put("page_size", 1)
        val response = executeJson(
            Request.Builder()
                .url("$API_BASE/data_sources/$dataSourceId/query")
                .notionHeaders(token)
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        )
        val results = response.optJSONArray("results") ?: return null
        if (results.length() > 0) return results.getJSONObject(0).getString("id")

        // Some Notion data sources can list title values correctly but fail exact title filters.
        // Fall back to scanning the first page locally; this keeps sync robust for personal daily logs.
        return findPageByTitleByScanning(token, dataSourceId, title)
    }

    private fun findPageByTitleByScanning(token: String, dataSourceId: String, title: String): String? {
        val body = JSONObject().put("page_size", 100)
        val response = executeJson(
            Request.Builder()
                .url("$API_BASE/data_sources/$dataSourceId/query")
                .notionHeaders(token)
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        )
        val results = response.optJSONArray("results") ?: return null
        repeat(results.length()) { index ->
            val page = results.getJSONObject(index)
            val pageTitle = page.optJSONObject("properties")
                ?.optJSONObject(PROPERTY_NAME)
                ?.optJSONArray("title")
                ?.plainText()
                ?.trim()
            if (pageTitle == title) return page.getString("id")
        }
        return null
    }

    private fun createPage(token: String, dataSourceId: String, properties: JSONObject): JSONObject {
        val body = JSONObject()
            .put(
                "parent",
                JSONObject()
                    .put("type", "data_source_id")
                    .put("data_source_id", dataSourceId)
            )
            .put("properties", properties)
        return executeJson(
            Request.Builder()
                .url("$API_BASE/pages")
                .notionHeaders(token)
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        )
    }

    private fun updatePage(token: String, pageId: String, properties: JSONObject): JSONObject {
        val body = JSONObject().put("properties", properties)
        return executeJson(
            Request.Builder()
                .url("$API_BASE/pages/$pageId")
                .notionHeaders(token)
                .patch(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        )
    }

    private fun buildProperties(record: SleepRecord, title: String): JSONObject {
        val properties = JSONObject().put(
            PROPERTY_NAME,
            JSONObject().put(
                "title",
                JSONArray().put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", JSONObject().put("content", title))
                )
            )
        )
        record.wakeUpTime?.let {
            properties.put(PROPERTY_WAKE_UP, dateProperty(it.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)))
        }
        record.sleepTime?.let {
            properties.put(PROPERTY_SLEEP, dateProperty(it.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)))
        }
        record.sleepHours?.let {
            properties.put(PROPERTY_SLEEP_HOURS, JSONObject().put("number", it))
        }
        return properties
    }

    private fun buildDailyNoteProperties(record: SleepRecord): JSONObject {
        val properties = JSONObject()
        record.wakeUpTime?.let {
            properties.put(PROPERTY_WAKE_UP, dateProperty(it.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)))
        }
        record.sleepTime?.let {
            properties.put(PROPERTY_SLEEP, dateProperty(it.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)))
        }
        record.sleepHours?.let {
            properties.put(PROPERTY_SLEEP_HOURS, JSONObject().put("number", it))
        }
        return properties
    }

    private fun dateProperty(start: String): JSONObject =
        JSONObject().put("date", JSONObject().put("start", start))

    private fun buildCandidateTitles(record: SleepRecord, title: String): List<String> {
        val titles = mutableListOf(title, "$title 作息记录")
        val wakeDate = record.wakeUpTime?.toLocalDate()
        if (wakeDate != null && wakeDate != record.date) {
            titles += wakeDate.toString()
            titles += "$wakeDate 作息记录"
        }
        return titles.distinct()
    }

    private fun buildDailyNoteCandidateTitles(date: LocalDate): List<String> =
        listOf(
            date.toString(),
            "${date.year}/${date.monthValue}/${date.dayOfMonth}",
            "%04d/%02d/%02d".format(date.year, date.monthValue, date.dayOfMonth),
            "${date.year}年${date.monthValue}月${date.dayOfMonth}日",
            "@${date.year}年${date.monthValue}月${date.dayOfMonth}日",
            "@${date.year}年${date.monthValue}月${date.dayOfMonth}日 "
        ).distinct()

    private fun executeJson(request: Request): JSONObject {
        var attempt = 0
        while (true) {
            val result = synchronized(NotionRequestGate) {
                val elapsed = System.currentTimeMillis() - NotionRequestGate.lastRequestAtMillis
                val spacing = MIN_REQUEST_INTERVAL_MILLIS - elapsed
                if (spacing > 0) Thread.sleep(spacing)
                httpClient.newCall(request).execute().use { response ->
                    NotionRequestGate.lastRequestAtMillis = System.currentTimeMillis()
                    Triple(response.code, response.headers["Retry-After"], response.body?.string().orEmpty())
                }
            }

            val (code, retryAfterHeader, text) = result
            if (code in 200..299) {
                return if (text.isBlank()) JSONObject() else JSONObject(text)
            }

            val message = runCatching { JSONObject(text).optString("message") }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "HTTP $code"
            val retryable = code == 429 || code == 529
            if (!retryable || attempt >= MAX_RATE_LIMIT_RETRIES) {
                throw IOException("Notion 请求失败：$message")
            }

            val retryAfterSeconds = retryAfterHeader?.toLongOrNull()
                ?: runCatching {
                    JSONObject(text)
                        .optJSONObject("additional_data")
                        ?.optString("retry_after")
                        ?.toLongOrNull()
                }.getOrNull()
                ?: min(1L shl attempt, MAX_FALLBACK_RETRY_SECONDS)
            val jitterMillis = (0..250).random().toLong()
            Thread.sleep((retryAfterSeconds.coerceAtMost(MAX_RETRY_AFTER_SECONDS) * 1_000L) + jitterMillis)
            attempt++
        }
    }

    private fun Request.Builder.notionHeaders(token: String): Request.Builder =
        header("Authorization", "Bearer ${token.trim()}")
            .header("Notion-Version", NOTION_API_VERSION)
            .header("Content-Type", "application/json")

    private fun normalizeDatabaseId(input: String): String {
        val pathPart = input.trim().substringBefore('?').substringAfterLast('/')
        val compact = pathPart.replace("-", "")
        val candidate = if (compact.matches(Regex("[0-9a-fA-F]{32}"))) {
            compact
        } else {
            Regex("[0-9a-fA-F]{32}").findAll(compact).lastOrNull()?.value.orEmpty()
        }
        if (!candidate.matches(Regex("[0-9a-fA-F]{32}"))) {
            throw IllegalArgumentException("Database ID 格式不正确")
        }
        // Notion accepts IDs copied from the UI in either form, but the
        // current data_sources endpoint requires a canonical UUID path.
        return buildString {
            append(candidate.substring(0, 8))
            append('-')
            append(candidate.substring(8, 12))
            append('-')
            append(candidate.substring(12, 16))
            append('-')
            append(candidate.substring(16, 20))
            append('-')
            append(candidate.substring(20))
        }
    }

    private fun JSONArray.plainText(): String {
        val builder = StringBuilder()
        repeat(length()) { index ->
            val item = optJSONObject(index)
            builder.append(
                item?.optString("plain_text")
                    ?.takeIf { it.isNotBlank() }
                    ?: item?.optJSONObject("text")?.optString("content").orEmpty()
            )
        }
        return builder.toString()
    }

    data class SyncResult(
        val pageUrl: String,
        val updatedExistingRecord: Boolean,
        val dailyNoteSyncMessage: String? = null
    )

    private companion object {
        const val API_BASE = "https://api.notion.com/v1"
        const val NOTION_API_VERSION = "2026-03-11"
        const val MIN_REQUEST_INTERVAL_MILLIS = 350L
        const val MAX_RATE_LIMIT_RETRIES = 4
        const val MAX_RETRY_AFTER_SECONDS = 60L
        const val MAX_FALLBACK_RETRY_SECONDS = 30L
        const val PROPERTY_NAME = "Name"
        const val PROPERTY_WAKE_UP = "起床时间"
        const val PROPERTY_SLEEP = "睡觉时间"
        const val PROPERTY_SLEEP_HOURS = "睡眠时间(时)"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val EXPECTED_PROPERTIES = linkedMapOf(
            PROPERTY_NAME to "title",
            PROPERTY_WAKE_UP to "date",
            PROPERTY_SLEEP to "date",
            PROPERTY_SLEEP_HOURS to "number"
        )
    }
}
