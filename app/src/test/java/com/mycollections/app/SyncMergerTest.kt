package com.mycollections.app

import com.mycollections.app.data.local.DeletedItemEntity
import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.share.UrlNormalizer
import com.mycollections.app.data.sync.SyncMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergerTest {

    private fun sampleItem(
        id: String,
        url: String,
        title: String,
        updatedAt: String,
        savedAt: String = "2026-01-01T00:00:00Z"
    ) = SavedItem(
        id = id,
        title = title,
        platform = Platform.INSTAGRAM,
        url = url,
        savedAt = savedAt,
        updatedAt = updatedAt
    )

    @Test
    fun lastWriteWinsByUpdatedAtAndNeverSilentlyDeletes() {
        val local = listOf(
            sampleItem("id-1", "https://www.instagram.com/p/1", "本機較新標題", "2026-02-10T12:00:00Z"),
            sampleItem("id-2", "https://www.instagram.com/p/2", "本機較舊標題", "2026-02-01T12:00:00Z"),
            sampleItem("id-local-only", "https://www.instagram.com/p/local", "離線新增", "2026-02-11T08:00:00Z")
        )
        val remote = listOf(
            sampleItem("id-1", "https://www.instagram.com/p/1", "雲端較舊標題", "2026-02-05T12:00:00Z"),
            sampleItem("id-2", "https://www.instagram.com/p/2", "雲端較新標題", "2026-02-12T12:00:00Z"),
            sampleItem("id-remote-only", "https://www.instagram.com/p/remote", "外部助理新增", "2026-02-12T09:00:00Z")
        )

        val result = SyncMerger.merge(local, remote, emptyList())

        assertTrue(result.localChanged)
        assertTrue(result.remoteNeedsUpload)
        assertEquals(4, result.mergedItems.size)
        assertEquals(1, result.addedFromRemoteCount)
        assertEquals(1, result.updatedFromRemoteCount)

        val byId = result.mergedItems.associateBy { it.id }
        assertEquals("本機較新標題", byId["id-1"]?.title)
        assertEquals("雲端較新標題", byId["id-2"]?.title)
        assertEquals("離線新增", byId["id-local-only"]?.title)
        assertEquals("外部助理新增", byId["id-remote-only"]?.title)
    }

    @Test
    fun explicitLocalDeletionHonoredUnlessRemoteIsNewer() {
        val urlDeleted = "https://www.instagram.com/p/deleted"
        val urlResurrected = "https://www.instagram.com/p/resurrected"

        val remote = listOf(
            sampleItem("del-1", urlDeleted, "已被刪除", "2026-02-01T10:00:00Z"),
            sampleItem("res-1", urlResurrected, "雲端重新編輯", "2026-02-15T10:00:00Z")
        )
        val tombstones = listOf(
            DeletedItemEntity("del-1", UrlNormalizer.dedupeKey(urlDeleted), "2026-02-10T10:00:00Z"),
            DeletedItemEntity("res-1", UrlNormalizer.dedupeKey(urlResurrected), "2026-02-10T10:00:00Z")
        )

        val result = SyncMerger.merge(emptyList(), remote, tombstones)

        assertEquals(1, result.mergedItems.size)
        assertEquals("res-1", result.mergedItems.first().id)
        assertEquals(listOf("res-1"), result.tombstonesToClear)
        assertTrue(result.remoteNeedsUpload)
    }

    @Test
    fun identicalSidesRequireNoWrites() {
        val items = listOf(
            sampleItem("id-1", "https://www.instagram.com/p/same", "同步完成項目", "2026-02-10T10:00:00Z")
        )
        val result = SyncMerger.merge(items, items, emptyList())
        assertFalse(result.localChanged)
        assertFalse(result.remoteNeedsUpload)
    }
}
