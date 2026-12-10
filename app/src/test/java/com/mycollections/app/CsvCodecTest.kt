package com.mycollections.app

import com.mycollections.app.data.io.CsvCodec
import com.mycollections.app.data.io.ImportRowStatus
import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.share.UrlNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvCodecTest {

    @Test
    fun previewParsesQuotedFieldsDetectsDuplicatesAndErrors() {
        val csv = "\uFEFF" + """
            title,platform,authorName,authorUsername,url,savedAt,category,tags,notes
            "殺球發力, 基礎教學",instagram,羽球教練,coach_b,https://www.instagram.com/p/AAA111/?igsh=xyz,2025-11-01T10:00:00Z,羽球,殺球;發力,"記得轉體
            下壓"
            重複的舊貼文,facebook,老王,wang,https://www.facebook.com/posts/existing,2025-10-01,健身,重訓,已存在
            檔案內重複,instagram,羽球教練,coach_b,https://instagram.com/p/AAA111/,2025-11-02,羽球,殺球,同檔重複
            錯誤平台列,tiktok,小明,ming,https://example.com/1,2025-11-02,美食,,無效平台
            錯誤日期列,threads,小美,mei,https://www.threads.net/@mei/post/BBB222,not-a-date,福岡,,日期錯誤
        """.trimIndent()

        val existing = setOf(UrlNormalizer.dedupeKey("https://www.facebook.com/posts/existing"))
        val preview = CsvCodec.previewImport(csv, existing)

        assertNull(preview.fatalError)
        assertEquals(5, preview.totalRows)
        assertEquals(1, preview.newItems.size)
        assertEquals(2, preview.duplicateCount)
        assertEquals(2, preview.errorCount)

        val item = preview.newItems.first()
        assertEquals("殺球發力, 基礎教學", item.title)
        assertEquals(Platform.INSTAGRAM, item.platform)
        assertEquals(listOf("殺球", "發力"), item.tags)
        assertTrue(item.notes.contains("\n"))
        assertEquals("https://www.instagram.com/p/AAA111", item.url)

        val statuses = preview.rows.map { it.status }
        assertEquals(
            listOf(
                ImportRowStatus.NEW,
                ImportRowStatus.DUPLICATE,
                ImportRowStatus.DUPLICATE,
                ImportRowStatus.ERROR,
                ImportRowStatus.ERROR
            ),
            statuses
        )
    }

    @Test
    fun handles600RowsInSingleImportWithoutCreatingDuplicates() {
        val sb = StringBuilder()
        sb.appendLine(CsvCodec.HEADER_LINE)
        for (i in 1..600) {
            val platform = when (i % 3) {
                0 -> "facebook"
                1 -> "instagram"
                else -> "threads"
            }
            val url = when (platform) {
                "facebook" -> "https://www.facebook.com/user$i/posts/$i"
                "instagram" -> "https://www.instagram.com/p/CODE$i/"
                else -> "https://www.threads.net/@user$i/post/T$i"
            }
            sb.appendLine("貼文 $i,$platform,作者$i,user$i,$url,2025-12-01,羽球,標籤A;標籤B,備註$i")
        }

        val preview = CsvCodec.previewImport(sb.toString(), emptySet())
        assertNull(preview.fatalError)
        assertEquals(600, preview.totalRows)
        assertEquals(600, preview.newItems.size)
        assertEquals(0, preview.duplicateCount)
        assertEquals(0, preview.errorCount)
    }

    @Test
    fun rejectsMissingRequiredHeaders() {
        val badCsv = "title,url\nTest,https://www.instagram.com/p/123"
        val preview = CsvCodec.previewImport(badCsv, emptySet())
        assertNotNull(preview.fatalError)
        assertEquals(0, preview.newItems.size)
    }

    @Test
    fun exportMatchesExactHeaderAndRoundTrips() {
        val items = listOf(
            SavedItem(
                title = "博多拉麵推薦, 必吃",
                platform = Platform.THREADS,
                authorName = "美食家",
                authorUsername = "foodie_tw",
                url = "https://www.threads.net/@foodie_tw/post/XYZ999",
                savedAt = "2026-01-15T08:00:00Z",
                category = "福岡",
                tags = listOf("拉麵", "博多"),
                notes = "營業到半夜 \"超推\""
            )
        )

        val csv = CsvCodec.exportCsv(items)
        val firstLine = csv.lineSequence().first()
        assertEquals(CsvCodec.HEADER_LINE, firstLine)

        val rePreview = CsvCodec.previewImport(csv, emptySet())
        assertNull(rePreview.fatalError)
        assertEquals(1, rePreview.newItems.size)
        val parsed = rePreview.newItems.first()
        assertEquals(items.first().title, parsed.title)
        assertEquals(items.first().platform, parsed.platform)
        assertEquals(items.first().tags, parsed.tags)
        assertEquals(items.first().notes, parsed.notes)
        assertEquals(items.first().category, parsed.category)
    }
}
