package com.mycollections.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.share.UrlNormalizer

@Entity(
    tableName = "saved_items",
    indices = [
        Index(value = ["dedupeUrl"], unique = true),
        Index(value = ["category"]),
        Index(value = ["platform"]),
        Index(value = ["savedAt"])
    ]
)
data class SavedItemEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val platform: Platform,
    val authorName: String,
    val authorUsername: String,
    val url: String,
    val dedupeUrl: String,
    val savedAt: String,
    val category: String,
    val tags: List<String>,
    val notes: String,
    val thumbnailUrl: String,
    val sourceCollection: String,
    val updatedAt: String
) {
    fun toDomain(): SavedItem = SavedItem(
        id = id,
        title = title,
        platform = platform,
        authorName = authorName,
        authorUsername = authorUsername,
        url = url,
        savedAt = savedAt,
        category = category,
        tags = tags,
        notes = notes,
        thumbnailUrl = thumbnailUrl,
        sourceCollection = sourceCollection,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(item: SavedItem): SavedItemEntity {
            val canonical = UrlNormalizer.canonicalizeUrl(item.url)
            return SavedItemEntity(
                id = item.id,
                title = item.title,
                platform = item.platform,
                authorName = item.authorName,
                authorUsername = item.authorUsername,
                url = canonical,
                dedupeUrl = UrlNormalizer.dedupeKey(canonical),
                savedAt = item.savedAt,
                category = item.category.trim(),
                tags = item.tags.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                notes = item.notes,
                thumbnailUrl = item.thumbnailUrl,
                sourceCollection = item.sourceCollection,
                updatedAt = item.updatedAt
            )
        }
    }
}
