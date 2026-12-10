package com.mycollections.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DeletedItemDao {

    @Query("SELECT * FROM deleted_items")
    suspend fun getAll(): List<DeletedItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tombstone: DeletedItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tombstones: List<DeletedItemEntity>)

    @Query("DELETE FROM deleted_items WHERE id = :id OR dedupeUrl = :dedupeUrl")
    suspend fun clearForItem(id: String, dedupeUrl: String)

    @Query("DELETE FROM deleted_items WHERE id IN (:ids)")
    suspend fun clearByIds(ids: List<String>)
}
