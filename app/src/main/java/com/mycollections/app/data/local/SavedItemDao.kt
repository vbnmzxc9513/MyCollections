package com.mycollections.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedItemDao {

    @Query("SELECT * FROM saved_items ORDER BY savedAt DESC, updatedAt DESC")
    fun observeAll(): Flow<List<SavedItemEntity>>

    @Query("SELECT * FROM saved_items ORDER BY savedAt DESC, updatedAt DESC")
    suspend fun getAll(): List<SavedItemEntity>

    @Query("SELECT * FROM saved_items WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<SavedItemEntity?>

    @Query("SELECT * FROM saved_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SavedItemEntity?

    @Query("SELECT * FROM saved_items WHERE dedupeUrl = :dedupeUrl LIMIT 1")
    suspend fun getByDedupeUrl(dedupeUrl: String): SavedItemEntity?

    @Query("SELECT dedupeUrl FROM saved_items")
    suspend fun getAllDedupeUrls(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: SavedItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<SavedItemEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SavedItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SavedItemEntity>)

    @Update
    suspend fun update(item: SavedItemEntity)

    @Query("DELETE FROM saved_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM saved_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("UPDATE saved_items SET category = :newCategory, updatedAt = :updatedAt WHERE id IN (:ids)")
    suspend fun updateCategoryForIds(ids: List<String>, newCategory: String, updatedAt: String)

    @Query("UPDATE saved_items SET category = :newName, updatedAt = :updatedAt WHERE category = :oldName")
    suspend fun renameCategoryInItems(oldName: String, newName: String, updatedAt: String)

    @Query("UPDATE saved_items SET category = '', updatedAt = :updatedAt WHERE category = :categoryName")
    suspend fun moveCategoryItemsToInbox(categoryName: String, updatedAt: String)

    @Query("SELECT COUNT(*) FROM saved_items")
    suspend fun countAll(): Int
}
