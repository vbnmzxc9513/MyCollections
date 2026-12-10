package com.mycollections.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local deletion tombstone so Drive sync distinguishes explicit user deletions
 * from items added remotely or by an external assistant.
 */
@Entity(tableName = "deleted_items")
data class DeletedItemEntity(
    @PrimaryKey
    val id: String,
    val dedupeUrl: String,
    val deletedAt: String
)
