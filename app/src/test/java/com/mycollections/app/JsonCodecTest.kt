package com.mycollections.app

import com.mycollections.app.data.io.JsonCodec
import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.share.UrlNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonCodecTest {

    @Test
    fun encodesPrettyPrintedTopLevelJsonArrayAndDecodesCleanly() {
        val item = SavedItem(
            id = "uuid-1234",
            title = "白馬滑雪攻略",
            platform = Platform.INSTAGRAM,
            authorName = "雪友小陳",
            authorUsername = "snow_chen",
            url = "https://www.instagram.com/p/SKI2026",
            savedAt = "2026-01-20T09:00:00Z",
            category = "滑雪",
            tags = listOf("白馬", "單板"),
            notes = "二月粉雪最讚",
            thumbnailUrl = "https://example.com/thumb.jpg",
            sourceCollection = "冬季旅行",
            updatedAt = "2026-01-21T12:00:00Z"
        )

        val encoded = JsonCodec.encodeItems(listOf(item))
        assertTrue(encoded.trimStart().startsWith("["))
        assertTrue(encoded.contains("\"updatedAt\""))
        assertTrue(encoded.contains("\"sourceCollection\": \"冬季旅行\""))
        assertTrue(encoded.contains("\"platform\": \"instagram\""))

        val decoded = JsonCodec.decodeItems(encoded)
        assertEquals(1, decoded.size)
        assertEquals(item, decoded.first())
    }

    @Test
    fun previewJsonImportSkipsDuplicatesByUrl() {
        val raw = """
            [
              {
                "id": "1",
                "title": "已存在項目",
                "platform": "facebook",
                "url": "https://www.facebook.com/posts/100?fbclid=abc",
                "savedAt": "2025-12-01"
              },
              {
                "id": "2",
                "title": "全新項目",
                "platform": "threads",
                "url": "https://www.threads.com/@user/post/200",
                "savedAt": "2025-12-02",
                "category": "學習",
                "tags": ["AI", "筆記"]
              }
            ]
        """.trimIndent()

        val existing = setOf(UrlNormalizer.dedupeKey("https://www.facebook.com/posts/100"))
        val preview = JsonCodec.previewImport(raw, existing)

        assertNull(preview.fatalError)
        assertEquals(2, preview.totalRows)
        assertEquals(1, preview.newItems.size)
        assertEquals(1, preview.duplicateCount)
        assertEquals(0, preview.errorCount)
        assertEquals("全新項目", preview.newItems.first().title)
        assertEquals(listOf("AI", "筆記"), preview.newItems.first().tags)
    }
}
