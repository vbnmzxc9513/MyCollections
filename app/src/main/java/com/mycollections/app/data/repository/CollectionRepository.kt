package com.mycollections.app.data.repository

import androidx.room.withTransaction
import com.mycollections.app.data.io.CsvCodec
import com.mycollections.app.data.io.ImportPreview
import com.mycollections.app.data.io.JsonCodec
import com.mycollections.app.data.local.AppDatabase
import com.mycollections.app.data.local.BackupEntry
import com.mycollections.app.data.local.CategoryEntity
import com.mycollections.app.data.local.DeletedItemEntity
import com.mycollections.app.data.local.LocalBackupManager
import com.mycollections.app.data.local.SavedItemEntity
import com.mycollections.app.data.model.CategoryInfo
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.share.UrlNormalizer
import com.mycollections.app.data.sync.SyncManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant

sealed class SaveItemResult {
    data class Saved(val item: SavedItem) : SaveItemResult()
    data class Duplicate(val existingItem: SavedItem) : SaveItemResult()
    data class Invalid(val reason: String) : SaveItemResult()
}

data class ImportExecutionReport(
    val importedCount: Int,
    val skippedDuplicateCount: Int,
    val errorCount: Int
)

class CollectionRepository(
    private val database: AppDatabase,
    private val syncManager: SyncManager,
    private val backupManager: LocalBackupManager
) {
    private val itemDao = database.savedItemDao()
    private val categoryDao = database.categoryDao()
    private val deletedDao = database.deletedItemDao()

    fun observeAllItems(): Flow<List<SavedItem>> =
        itemDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeItemById(id: String): Flow<SavedItem?> =
        itemDao.observeById(id).map { it?.toDomain() }

    fun observeCategoriesWithCounts(): Flow<List<CategoryInfo>> =
        combine(categoryDao.observeAll(), itemDao.observeAll()) { categories, items ->
            val countsByCat = items
                .filter { it.category.isNotBlank() }
                .groupingBy { it.category }
                .eachCount()

            val knownNames = categories.map { it.name }.toSet()
            val extraNames = countsByCat.keys.filter { it !in knownNames }.sorted()

            val result = categories.map { cat ->
                CategoryInfo(
                    name = cat.name,
                    sortOrder = cat.sortOrder,
                    itemCount = countsByCat[cat.name] ?: 0
                )
            } + extraNames.mapIndexed { idx, extra ->
                CategoryInfo(
                    name = extra,
                    sortOrder = categories.size + idx,
                    itemCount = countsByCat[extra] ?: 0
                )
            }
            result
        }

    suspend fun getAllItemsSnapshot(): List<SavedItem> =
        itemDao.getAll().map { it.toDomain() }

    suspend fun getAllCategoryNames(): List<String> =
        categoryDao.getAll().map { it.name }

    suspend fun getItemById(id: String): SavedItem? =
        itemDao.getById(id)?.toDomain()

    suspend fun findByUrl(rawUrl: String): SavedItem? {
        val dedupe = UrlNormalizer.dedupeKey(rawUrl)
        return itemDao.getByDedupeUrl(dedupe)?.toDomain()
    }

    suspend fun addItem(item: SavedItem): SaveItemResult {
        val canonical = UrlNormalizer.canonicalizeUrl(item.url)
        if (!UrlNormalizer.isValidHttpUrl(canonical)) {
            return SaveItemResult.Invalid("請輸入有效的網址（需以 http:// 或 https:// 開頭）")
        }

        val dedupeKey = UrlNormalizer.dedupeKey(canonical)
        val existing = itemDao.getByDedupeUrl(dedupeKey)
        if (existing != null) {
            return SaveItemResult.Duplicate(existing.toDomain())
        }

        val nowIso = Instant.now().toString()
        val normalized = item.copy(
            url = canonical,
            category = item.category.trim(),
            tags = item.tags.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            savedAt = item.savedAt.ifBlank { nowIso },
            updatedAt = nowIso
        )

        database.withTransaction {
            ensureCategoryExistsLocked(normalized.category)
            deletedDao.clearForItem(normalized.id, dedupeKey)
            val inserted = itemDao.insertIgnore(SavedItemEntity.fromDomain(normalized))
            if (inserted == -1L) {
                // Rare race condition; handled below
            }
        }

        syncManager.notifyLocalChange()
        return SaveItemResult.Saved(normalized)
    }

    suspend fun updateItem(item: SavedItem): SaveItemResult {
        val canonical = UrlNormalizer.canonicalizeUrl(item.url)
        if (!UrlNormalizer.isValidHttpUrl(canonical)) {
            return SaveItemResult.Invalid("請輸入有效的網址（需以 http:// 或 https:// 開頭）")
        }

        val dedupeKey = UrlNormalizer.dedupeKey(canonical)
        val existingByUrl = itemDao.getByDedupeUrl(dedupeKey)
        if (existingByUrl != null && existingByUrl.id != item.id) {
            return SaveItemResult.Duplicate(existingByUrl.toDomain())
        }

        val nowIso = Instant.now().toString()
        val updated = item.copy(
            url = canonical,
            category = item.category.trim(),
            tags = item.tags.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            updatedAt = nowIso
        )

        database.withTransaction {
            ensureCategoryExistsLocked(updated.category)
            itemDao.upsert(SavedItemEntity.fromDomain(updated))
        }

        syncManager.notifyLocalChange()
        return SaveItemResult.Saved(updated)
    }

    suspend fun deleteItem(id: String) {
        bulkDelete(listOf(id))
    }

    suspend fun bulkDelete(ids: List<String>) {
        if (ids.isEmpty()) return
        val nowIso = Instant.now().toString()
        database.withTransaction {
            val tombstones = ids.mapNotNull { id ->
                itemDao.getById(id)?.let { entity ->
                    DeletedItemEntity(
                        id = entity.id,
                        dedupeUrl = entity.dedupeUrl,
                        deletedAt = nowIso
                    )
                }
            }
            if (tombstones.isNotEmpty()) {
                deletedDao.upsertAll(tombstones)
            }
            itemDao.deleteByIds(ids)
        }
        syncManager.notifyLocalChange()
    }

    suspend fun bulkMoveCategory(ids: List<String>, targetCategory: String) {
        if (ids.isEmpty()) return
        val cleaned = targetCategory.trim()
        val nowIso = Instant.now().toString()
        database.withTransaction {
            ensureCategoryExistsLocked(cleaned)
            itemDao.updateCategoryForIds(ids, cleaned, nowIso)
        }
        syncManager.notifyLocalChange()
    }

    suspend fun bulkAddTags(ids: List<String>, tagsToAdd: List<String>) {
        val cleanedTags = tagsToAdd.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty() || cleanedTags.isEmpty()) return
        val nowIso = Instant.now().toString()
        database.withTransaction {
            for (id in ids) {
                val entity = itemDao.getById(id) ?: continue
                val merged = (entity.tags + cleanedTags).distinct()
                if (merged != entity.tags) {
                    itemDao.update(entity.copy(tags = merged, updatedAt = nowIso))
                }
            }
        }
        syncManager.notifyLocalChange()
    }

    suspend fun createCategory(name: String): Result<Unit> {
        val cleaned = name.trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("分類名稱不可為空"))
        }
        if (cleaned == "全部" || cleaned == "收件匣") {
            return Result.failure(IllegalArgumentException("「$cleaned」為系統保留名稱"))
        }
        val exists = categoryDao.exists(cleaned)
        if (exists) {
            return Result.failure(IllegalArgumentException("分類「$cleaned」已存在"))
        }
        val nextOrder = categoryDao.maxSortOrder() + 1
        categoryDao.insertIgnore(CategoryEntity(name = cleaned, sortOrder = nextOrder))
        return Result.success(Unit)
    }

    suspend fun renameCategory(oldName: String, newName: String): Result<Unit> {
        val cleanedNew = newName.trim()
        if (cleanedNew.isBlank()) {
            return Result.failure(IllegalArgumentException("分類名稱不可為空"))
        }
        if (cleanedNew == "全部" || cleanedNew == "收件匣") {
            return Result.failure(IllegalArgumentException("「$cleanedNew」為系統保留名稱"))
        }
        if (oldName == cleanedNew) return Result.success(Unit)
        if (categoryDao.exists(cleanedNew)) {
            return Result.failure(IllegalArgumentException("分類「$cleanedNew」已存在"))
        }

        val nowIso = Instant.now().toString()
        var affectedItems = false
        database.withTransaction {
            val allCats = categoryDao.getAll()
            val oldOrder = allCats.firstOrNull { it.name == oldName }?.sortOrder
                ?: (categoryDao.maxSortOrder() + 1)
            categoryDao.insertIgnore(CategoryEntity(name = cleanedNew, sortOrder = oldOrder))
            itemDao.renameCategoryInItems(oldName, cleanedNew, nowIso)
            categoryDao.deleteByName(oldName)
            affectedItems = true
        }
        if (affectedItems) {
            syncManager.notifyLocalChange()
        }
        return Result.success(Unit)
    }

    /**
     * Deletes a custom category and moves all of its items to Inbox (category = "").
     * Never deletes items.
     */
    suspend fun deleteCategory(name: String) {
        val nowIso = Instant.now().toString()
        database.withTransaction {
            itemDao.moveCategoryItemsToInbox(name, nowIso)
            categoryDao.deleteByName(name)
        }
        syncManager.notifyLocalChange()
    }

    suspend fun previewCsvImport(csvContent: String, sourceLabel: String = "CSV 檔案"): ImportPreview {
        val existingKeys = itemDao.getAllDedupeUrls().toSet()
        return CsvCodec.previewImport(csvContent, existingKeys, sourceLabel)
    }

    suspend fun previewJsonImport(jsonContent: String, sourceLabel: String = "JSON 檔案"): ImportPreview {
        val existingKeys = itemDao.getAllDedupeUrls().toSet()
        return JsonCodec.previewImport(jsonContent, existingKeys, sourceLabel)
    }

    suspend fun executeImport(preview: ImportPreview): ImportExecutionReport {
        if (preview.newItems.isEmpty()) {
            return ImportExecutionReport(
                importedCount = 0,
                skippedDuplicateCount = preview.duplicateCount,
                errorCount = preview.errorCount
            )
        }

        var actuallyInserted = 0
        var extraSkipped = 0

        database.withTransaction {
            val categoriesToAdd = preview.newItems
                .map { it.category.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            for (cat in categoriesToAdd) {
                ensureCategoryExistsLocked(cat)
            }

            val entities = preview.newItems.map { SavedItemEntity.fromDomain(it) }
            // Clear tombstones for any newly re-imported URLs
            for (entity in entities) {
                deletedDao.clearForItem(entity.id, entity.dedupeUrl)
            }

            val results = itemDao.insertAllIgnore(entities)
            results.forEach { rowId ->
                if (rowId != -1L) actuallyInserted++ else extraSkipped++
            }
        }

        if (actuallyInserted > 0) {
            syncManager.notifyLocalChange()
        }

        return ImportExecutionReport(
            importedCount = actuallyInserted,
            skippedDuplicateCount = preview.duplicateCount + extraSkipped,
            errorCount = preview.errorCount
        )
    }

    suspend fun exportCsvString(): String {
        val items = getAllItemsSnapshot()
        return CsvCodec.exportCsv(items)
    }

    suspend fun exportJsonString(): String {
        val items = getAllItemsSnapshot()
        return JsonCodec.encodeItems(items)
    }

    suspend fun listLocalBackups(): List<BackupEntry> = backupManager.listBackups()

    suspend fun restoreBackup(absolutePath: String): Int {
        val currentItems = getAllItemsSnapshot()
        backupManager.createBackup(currentItems, reason = "pre_restore")

        val backupItems = backupManager.readBackup(absolutePath)
        if (backupItems.isEmpty()) return 0

        val nowIso = Instant.now().toString()
        database.withTransaction {
            val entities = backupItems.map { item ->
                SavedItemEntity.fromDomain(item.copy(updatedAt = nowIso))
            }
            for (cat in backupItems.map { it.category.trim() }.filter { it.isNotBlank() }.distinct()) {
                ensureCategoryExistsLocked(cat)
            }
            for (entity in entities) {
                deletedDao.clearForItem(entity.id, entity.dedupeUrl)
            }
            itemDao.upsertAll(entities)
        }
        syncManager.notifyLocalChange()
        return backupItems.size
    }

    private suspend fun ensureCategoryExistsLocked(category: String) {
        val cleaned = category.trim()
        if (cleaned.isBlank()) return
        if (!categoryDao.exists(cleaned)) {
            val nextOrder = categoryDao.maxSortOrder() + 1
            categoryDao.insertIgnore(CategoryEntity(name = cleaned, sortOrder = nextOrder))
        }
    }
}
