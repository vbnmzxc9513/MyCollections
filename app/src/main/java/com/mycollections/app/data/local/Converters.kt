package com.mycollections.app.data.local

import androidx.room.TypeConverter
import com.mycollections.app.data.model.Platform
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromPlatform(platform: Platform): String = platform.serializedValue

    @TypeConverter
    fun toPlatform(raw: String): Platform =
        Platform.fromStringOrNull(raw) ?: Platform.FACEBOOK

    @TypeConverter
    fun fromTagsList(tags: List<String>): String = json.encodeToString(tags)

    @TypeConverter
    fun toTagsList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }
}
