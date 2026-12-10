package com.mycollections.app.data.io

import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.share.UrlNormalizer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.util.UUID

/**
 * Human-readable JSON codec storing collections as one JSON array, one object per saved item.
 */
object JsonCodec {

    val prettyJson: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun encodeItems(items: List<SavedItem>): String {
        return prettyJson.encodeToString(items)
    }

    fun decodeItems(rawJson: String): List<SavedItem> {
        val cleaned = rawJson.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()

        val element = prettyJson.parseToJsonElement(cleaned)
        val array = when (element) {
            is JsonArray -> element
            is JsonObject -> element["items"]?.jsonArray ?: JsonArray(emptyList())
            else -> throw IllegalArgumentException("JSON 根節點必須為陣列 [...]")
        }

        val nowIso = Instant.now().toString()
        return array.mapNotNull { entry ->
            val obj = runCatching { entry.jsonObject }.getOrNull() ?: return@mapNotNull null
            parseObjectOrNull(obj, nowIso)
        }
    }

    fun previewImport(
        rawJson: String,
        existingDedupeKeys: Set<String>,
        sourceLabel: String = "JSON 檔案"
    ): ImportPreview {
        val cleaned = rawJson.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            return ImportPreview(
                sourceLabel = sourceLabel,
                totalRows = 0,
                newItems = emptyList(),
                duplicateCount = 0,
                errorCount = 0,
                rows = emptyList(),
                fatalError = "JSON 檔案為空。"
            )
        }

        val rootElement = runCatching { prettyJson.parseToJsonElement(cleaned) }.getOrElse { ex ->
            return ImportPreview(
                sourceLabel = sourceLabel,
                totalRows = 0,
                newItems = emptyList(),
                duplicateCount = 0,
                errorCount = 0,
                rows = emptyList(),
                fatalError = "JSON 解析失敗：${ex.message}"
            )
        }

        val jsonArray = when (rootElement) {
            is JsonArray -> rootElement
            is JsonObject -> rootElement["items"] as? JsonArray
            else -> null
        } ?: return ImportPreview(
            sourceLabel = sourceLabel,
            totalRows = 0,
            newItems = emptyList(),
            duplicateCount = 0,
            errorCount = 0,
            rows = emptyList(),
            fatalError = "JSON 格式錯誤：預期為項目陣列 [...] "
        )

        val seenKeys = existingDedupeKeys.toMutableSet()
        val newItems = mutableListOf<SavedItem>()
        val previewRows = mutableListOf<ImportPreviewRow>()
        var duplicateCount = 0
        var errorCount = 0
        val nowIso = Instant.now().toString()

        jsonArray.forEachIndexed { idx, element ->
            val rowNum = idx + 1
            val obj = element as? JsonObject
            if (obj == null) {
                errorCount++
                previewRows.add(
                    ImportPreviewRow(
                        rowNumber = rowNum,
                        status = ImportRowStatus.ERROR,
                        message = "第 $rowNum 筆不是有效的 JSON 物件"
                    )
                )
                return@forEachIndexed
            }

            val rawTitle = obj.stringField("title")
            val rawUrl = obj.stringField("url")
            val rawPlatform = obj.stringField("platform")
            val rawSavedAt = obj.stringField("savedAt")

            if (rawUrl.isBlank()) {
                errorCount++
                previewRows.add(
                    ImportPreviewRow(
                        rowNumber = rowNum,
                        status = ImportRowStatus.ERROR,
                        rawTitle = rawTitle,
                        message = "缺少必填欄位 url"
                    )
                )
                return@forEachIndexed
            }

            val canonicalUrl = UrlNormalizer.canonicalizeUrl(rawUrl)
            if (!UrlNormalizer.isValidHttpUrl(canonicalUrl)) {
                errorCount++
                previewRows.add(
                    ImportPreviewRow(
                        rowNumber = rowNum,
                        status = ImportRowStatus.ERROR,
                        rawTitle = rawTitle,
                        rawUrl = rawUrl,
                        message = "URL 格式無效"
                    )
                )
                return@forEachIndexed
            }

            val platform = Platform.fromStringOrNull(rawPlatform)
                ?: if (rawPlatform.isBlank()) UrlNormalizer.detectPlatform(canonicalUrl) else null
            if (platform == null) {
                errorCount++
                previewRows.add(
                    ImportPreviewRow(
                        rowNumber = rowNum,
                        status = ImportRowStatus.ERROR,
                        rawTitle = rawTitle,
                        rawUrl = canonicalUrl,
                        message = "不支援的平台：$rawPlatform"
                    )
                )
                return@forEachIndexed
            }

            val parsedSavedAt = CsvCodec.parseIsoDateOrNull(rawSavedAt)
            if (rawSavedAt.isNotBlank() && parsedSavedAt == null) {
                errorCount++
                previewRows.add(
                    ImportPreviewRow(
                        rowNumber = rowNum,
                        status = ImportRowStatus.ERROR,
                        rawTitle = rawTitle,
                        rawUrl = canonicalUrl,
                        message = "savedAt 日期格式無效：$rawSavedAt"
                    )
                )
                return@forEachIndexed
            }

            val dedupeKey = UrlNormalizer.dedupeKey(canonicalUrl)
            if (dedupeKey in seenKeys) {
                duplicateCount++
                previewRows.add(
                    ImportPreviewRow(
                        rowNumber = rowNum,
                        status = ImportRowStatus.DUPLICATE,
                        rawTitle = rawTitle.ifBlank { canonicalUrl },
                        rawUrl = canonicalUrl,
                        message = "重複 URL，略過並保留現有項目"
                    )
                )
                return@forEachIndexed
            }

            val tags = parseTagsField(obj)
            val category = obj.stringField("category")
            val item = SavedItem(
                id = obj.stringField("id").ifBlank { UUID.randomUUID().toString() },
                title = rawTitle,
                platform = platform,
                authorName = obj.stringField("authorName"),
                authorUsername = obj.stringField("authorUsername").removePrefix("@"),
                url = canonicalUrl,
                savedAt = parsedSavedAt ?: nowIso,
                category = category,
                tags = tags,
                notes = obj.stringField("notes"),
                thumbnailUrl = obj.stringField("thumbnailUrl"),
                sourceCollection = obj.stringField("sourceCollection"),
                updatedAt = obj.stringField("updatedAt").ifBlank { nowIso }
            )

            seenKeys.add(dedupeKey)
            newItems.add(item)
            previewRows.add(
                ImportPreviewRow(
                    rowNumber = rowNum,
                    status = ImportRowStatus.NEW,
                    item = item,
                    rawTitle = item.displayTitle,
                    rawUrl = canonicalUrl,
                    message = if (category.isBlank()) "將匯入至收件匣" else "分類：$category"
                )
            )
        }

        return ImportPreview(
            sourceLabel = sourceLabel,
            totalRows = previewRows.size,
            newItems = newItems,
            duplicateCount = duplicateCount,
            errorCount = errorCount,
            rows = previewRows
        )
    }

    private fun parseObjectOrNull(obj: JsonObject, fallbackNow: String): SavedItem? {
        val rawUrl = obj.stringField("url")
        if (rawUrl.isBlank()) return null
        val canonicalUrl = UrlNormalizer.canonicalizeUrl(rawUrl)
        val platform = Platform.fromStringOrNull(obj.stringField("platform"))
            ?: UrlNormalizer.detectPlatform(canonicalUrl)
            ?: return null

        val savedAt = CsvCodec.parseIsoDateOrNull(obj.stringField("savedAt")) ?: fallbackNow
        val updatedAt = CsvCodec.parseIsoDateOrNull(obj.stringField("updatedAt")) ?: savedAt

        return SavedItem(
            id = obj.stringField("id").ifBlank { UUID.randomUUID().toString() },
            title = obj.stringField("title"),
            platform = platform,
            authorName = obj.stringField("authorName"),
            authorUsername = obj.stringField("authorUsername").removePrefix("@"),
            url = canonicalUrl,
            savedAt = savedAt,
            category = obj.stringField("category"),
            tags = parseTagsField(obj),
            notes = obj.stringField("notes"),
            thumbnailUrl = obj.stringField("thumbnailUrl"),
            sourceCollection = obj.stringField("sourceCollection"),
            updatedAt = updatedAt
        )
    }

    private fun JsonObject.stringField(key: String): String {
        val el = this[key] ?: return ""
        return runCatching { el.jsonPrimitive.contentOrNull.orEmpty().trim() }.getOrDefault("")
    }

    private fun parseTagsField(obj: JsonObject): List<String> {
        val el = obj["tags"] ?: return emptyList()
        return when (el) {
            is JsonArray -> el.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            is JsonPrimitive -> el.contentOrNull.orEmpty()
                .split(';')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            else -> emptyList()
        }
    }
}
