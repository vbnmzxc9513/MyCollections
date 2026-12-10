package com.mycollections.app.data.io

import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.share.UrlNormalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

enum class ImportRowStatus {
    NEW,
    DUPLICATE,
    ERROR
}

data class ImportPreviewRow(
    val rowNumber: Int,
    val status: ImportRowStatus,
    val item: SavedItem? = null,
    val rawTitle: String = "",
    val rawUrl: String = "",
    val message: String = ""
)

data class ImportPreview(
    val sourceLabel: String,
    val totalRows: Int,
    val newItems: List<SavedItem>,
    val duplicateCount: Int,
    val errorCount: Int,
    val rows: List<ImportPreviewRow>,
    val fatalError: String? = null
)

object CsvCodec {

    val REQUIRED_HEADERS = listOf(
        "title",
        "platform",
        "authorName",
        "authorUsername",
        "url",
        "savedAt",
        "category",
        "tags",
        "notes"
    )

    const val HEADER_LINE = "title,platform,authorName,authorUsername,url,savedAt,category,tags,notes"

    fun previewImport(
        csvContent: String,
        existingDedupeKeys: Set<String>,
        sourceLabel: String = "CSV 檔案"
    ): ImportPreview {
        val cleaned = csvContent.removePrefix("\uFEFF")
        val records = parseCsvRecords(cleaned)
        if (records.isEmpty()) {
            return ImportPreview(
                sourceLabel = sourceLabel,
                totalRows = 0,
                newItems = emptyList(),
                duplicateCount = 0,
                errorCount = 0,
                rows = emptyList(),
                fatalError = "檔案為空，沒有可匯入的資料。"
            )
        }

        val headerRow = records.first().map { it.trim() }
        val headerIndexMap = headerRow.mapIndexed { idx, name -> name.lowercase() to idx }.toMap()

        val missingHeaders = REQUIRED_HEADERS.filter { it.lowercase() !in headerIndexMap }
        if (missingHeaders.isNotEmpty()) {
            return ImportPreview(
                sourceLabel = sourceLabel,
                totalRows = 0,
                newItems = emptyList(),
                duplicateCount = 0,
                errorCount = 0,
                rows = emptyList(),
                fatalError = "CSV 欄位標題缺少：${missingHeaders.joinToString(", ")}。\n正確標題應為：$HEADER_LINE"
            )
        }

        val seenKeys = existingDedupeKeys.toMutableSet()
        val newItems = mutableListOf<SavedItem>()
        val previewRows = mutableListOf<ImportPreviewRow>()
        var duplicateCount = 0
        var errorCount = 0
        val nowIso = Instant.now().toString()

        val dataRows = records.drop(1)
        dataRows.forEachIndexed { idx, cols ->
            val rowNum = idx + 2 // 1-indexed including header row
            if (cols.all { it.isBlank() }) return@forEachIndexed

            fun col(name: String): String {
                val i = headerIndexMap[name.lowercase()] ?: return ""
                return cols.getOrNull(i)?.trim().orEmpty()
            }

            val rawTitle = col("title")
            val rawPlatform = col("platform")
            val authorName = col("authorName")
            val authorUsername = col("authorUsername").removePrefix("@")
            val rawUrl = col("url")
            val rawSavedAt = col("savedAt")
            val category = col("category")
            val rawTags = col("tags")
            val notes = col("notes")
            val thumbnailUrl = col("thumbnailUrl")
            val sourceCollection = col("sourceCollection")
            val rawId = col("id")

            if (rawUrl.isBlank()) {
                errorCount++
                previewRows.add(
                    ImportPreviewRow(
                        rowNumber = rowNum,
                        status = ImportRowStatus.ERROR,
                        rawTitle = rawTitle,
                        rawUrl = rawUrl,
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
                        message = "URL 格式無效：$rawUrl"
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
                        message = "不支援的平台「$rawPlatform」（僅支援 facebook / instagram / threads）"
                    )
                )
                return@forEachIndexed
            }

            val parsedSavedAt = parseIsoDateOrNull(rawSavedAt)
            if (rawSavedAt.isNotBlank() && parsedSavedAt == null) {
                errorCount++
                previewRows.add(
                    ImportPreviewRow(
                        rowNumber = rowNum,
                        status = ImportRowStatus.ERROR,
                        rawTitle = rawTitle,
                        rawUrl = canonicalUrl,
                        message = "savedAt 不是有效的 ISO 8601 日期格式：$rawSavedAt"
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
                        message = "重複 URL，將略過並保留現有項目"
                    )
                )
                return@forEachIndexed
            }

            val tags = rawTags.split(';')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            val item = SavedItem(
                id = rawId.ifBlank { UUID.randomUUID().toString() },
                title = rawTitle,
                platform = platform,
                authorName = authorName,
                authorUsername = authorUsername,
                url = canonicalUrl,
                savedAt = parsedSavedAt ?: nowIso,
                category = category,
                tags = tags,
                notes = notes,
                thumbnailUrl = thumbnailUrl,
                sourceCollection = sourceCollection,
                updatedAt = nowIso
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

    fun exportCsv(items: List<SavedItem>): String {
        val sb = StringBuilder()
        sb.append(HEADER_LINE).append("\r\n")
        for (item in items) {
            val fields = listOf(
                item.title,
                item.platform.serializedValue,
                item.authorName,
                item.authorUsername,
                item.url,
                item.savedAt,
                item.category,
                item.tags.joinToString(";"),
                item.notes
            )
            sb.append(fields.joinToString(",") { escapeCsvField(it) })
            sb.append("\r\n")
        }
        return sb.toString()
    }

    fun parseIsoDateOrNull(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        runCatching { return Instant.parse(trimmed).toString() }
        runCatching { return OffsetDateTime.parse(trimmed).toInstant().toString() }
        runCatching {
            val ldt = LocalDateTime.parse(trimmed)
            return ldt.toInstant(ZoneOffset.UTC).toString()
        }
        runCatching {
            val ld = LocalDate.parse(trimmed)
            return ld.toString()
        }
        return null
    }

    private fun escapeCsvField(value: String): String {
        val needsQuote = value.contains(',') ||
            value.contains('"') ||
            value.contains('\n') ||
            value.contains('\r')
        return if (needsQuote) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    /**
     * Full RFC 4180 CSV parser supporting quoted fields, escaped quotes, and embedded newlines.
     */
    internal fun parseCsvRecords(content: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = content.length

        while (i < n) {
            val c = content[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && content[i + 1] == '"') {
                        field.append('"')
                        i += 2
                    } else {
                        inQuotes = false
                        i++
                    }
                } else {
                    field.append(c)
                    i++
                }
            } else {
                when (c) {
                    '"' -> {
                        if (field.isEmpty()) {
                            inQuotes = true
                        } else {
                            field.append(c)
                        }
                        i++
                    }
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        i++
                    }
                    '\r' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        records.add(currentRow.toList())
                        currentRow.clear()
                        if (i + 1 < n && content[i + 1] == '\n') {
                            i += 2
                        } else {
                            i++
                        }
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        records.add(currentRow.toList())
                        currentRow.clear()
                        i++
                    }
                    else -> {
                        field.append(c)
                        i++
                    }
                }
            }
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            records.add(currentRow.toList())
        }

        return records
    }
}
