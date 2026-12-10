package com.mycollections.app.data.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID

/**
 * Core saved-post model matching the JSON schema stored in Google Drive
 * (My Drive/MyCollections/collections.json) and local Room storage.
 */
@Serializable
data class SavedItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val platform: Platform,
    val authorName: String = "",
    val authorUsername: String = "",
    val url: String,
    val savedAt: String = Instant.now().toString(),
    val category: String = "",
    val tags: List<String> = emptyList(),
    val notes: String = "",
    val thumbnailUrl: String = "",
    val sourceCollection: String = "",
    val updatedAt: String = Instant.now().toString()
) {
    val isInInbox: Boolean
        get() = category.isBlank()

    val displayTitle: String
        get() = title.ifBlank {
            when {
                authorName.isNotBlank() -> "$authorName 的${platform.displayName}貼文"
                authorUsername.isNotBlank() -> "@$authorUsername 的${platform.displayName}貼文"
                else -> url
            }
        }

    val displayAuthor: String
        get() = when {
            authorName.isNotBlank() && authorUsername.isNotBlank() -> "$authorName (@$authorUsername)"
            authorName.isNotBlank() -> authorName
            authorUsername.isNotBlank() -> "@$authorUsername"
            else -> "未知作者"
        }
}
