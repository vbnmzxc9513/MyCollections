package com.mycollections.app.data.sync

import com.mycollections.app.data.local.DeletedItemEntity
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.share.UrlNormalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

data class MergeResult(
    val mergedItems: List<SavedItem>,
    val localChanged: Boolean,
    val remoteNeedsUpload: Boolean,
    val tombstonesToClear: List<String>,
    val addedFromRemoteCount: Int,
    val updatedFromRemoteCount: Int
)

/**
 * Pure last-write-wins merge engine keyed by item id & canonical dedupe URL.
 * Guarantees:
 * - Never silently deletes items that only exist on one side.
 * - Uses updatedAt (falling back to savedAt) for conflict resolution.
 * - Respects explicit local deletion tombstones unless remote was edited more recently.
 */
object SyncMerger {

    fun merge(
        localItems: List<SavedItem>,
        remoteItems: List<SavedItem>,
        localTombstones: List<DeletedItemEntity>
    ): MergeResult {
        val tombstonesById = localTombstones.associateBy { it.id }
        val tombstonesByUrl = localTombstones.associateBy { it.dedupeUrl }

        val localById = localItems.associateBy { it.id }
        val localByUrl = localItems.associateBy { UrlNormalizer.dedupeKey(it.url) }

        val mergedByUrl = linkedMapOf<String, SavedItem>()
        val matchedLocalIds = mutableSetOf<String>()
        val tombstonesToClear = mutableListOf<String>()

        var localChanged = false
        var remoteNeedsUpload = false
        var addedFromRemote = 0
        var updatedFromRemote = 0

        // 1. Process remote items against local items and tombstones
        for (rawRemote in remoteItems) {
            val remoteCanonical = rawRemote.copy(url = UrlNormalizer.canonicalizeUrl(rawRemote.url))
            val remoteKey = UrlNormalizer.dedupeKey(remoteCanonical.url)

            val localMatch = localById[remoteCanonical.id] ?: localByUrl[remoteKey]
            if (localMatch != null) {
                matchedLocalIds.add(localMatch.id)
                val localTs = parseTimestamp(localMatch.updatedAt, localMatch.savedAt)
                val remoteTs = parseTimestamp(remoteCanonical.updatedAt, remoteCanonical.savedAt)

                val winner = if (remoteTs.isAfter(localTs)) {
                    // Remote is newer -> preserve stable id if URL matched different id
                    val resolved = if (remoteCanonical.id != localMatch.id) {
                        remoteCanonical.copy(id = localMatch.id)
                    } else {
                        remoteCanonical
                    }
                    if (resolved != localMatch) {
                        localChanged = true
                        updatedFromRemote++
                    }
                    resolved
                } else {
                    if (localMatch != remoteCanonical) {
                        remoteNeedsUpload = true
                    }
                    localMatch
                }
                mergedByUrl[UrlNormalizer.dedupeKey(winner.url)] = winner
            } else {
                // Only in remote: check if explicitly deleted locally
                val tombstone = tombstonesById[remoteCanonical.id] ?: tombstonesByUrl[remoteKey]
                if (tombstone != null) {
                    val deletedTs = parseTimestamp(tombstone.deletedAt, tombstone.deletedAt)
                    val remoteTs = parseTimestamp(remoteCanonical.updatedAt, remoteCanonical.savedAt)
                    if (remoteTs.isAfter(deletedTs)) {
                        // Remote item was modified after local deletion -> restore it
                        mergedByUrl[remoteKey] = remoteCanonical
                        tombstonesToClear.add(tombstone.id)
                        localChanged = true
                        addedFromRemote++
                    } else {
                        // Explicit local delete still wins -> remote must be updated to remove it
                        remoteNeedsUpload = true
                    }
                } else {
                    // Brand new item from Drive / external assistant -> add locally
                    mergedByUrl[remoteKey] = remoteCanonical
                    localChanged = true
                    addedFromRemote++
                }
            }
        }

        // 2. Keep all local items that were not present in remote (never silently delete!)
        for (localItem in localItems) {
            if (localItem.id !in matchedLocalIds) {
                val key = UrlNormalizer.dedupeKey(localItem.url)
                if (key !in mergedByUrl) {
                    mergedByUrl[key] = localItem
                    remoteNeedsUpload = true
                }
            }
        }

        val sortedMerged = mergedByUrl.values.sortedWith(
            compareByDescending<SavedItem> { parseTimestamp(it.savedAt, it.updatedAt) }
                .thenByDescending { parseTimestamp(it.updatedAt, it.savedAt) }
        )

        if (remoteItems.size != sortedMerged.size) {
            remoteNeedsUpload = true
        }

        return MergeResult(
            mergedItems = sortedMerged,
            localChanged = localChanged,
            remoteNeedsUpload = remoteNeedsUpload,
            tombstonesToClear = tombstonesToClear,
            addedFromRemoteCount = addedFromRemote,
            updatedFromRemoteCount = updatedFromRemote
        )
    }

    internal fun parseTimestamp(primary: String, fallback: String): Instant {
        parseInstantOrNull(primary)?.let { return it }
        parseInstantOrNull(fallback)?.let { return it }
        return Instant.EPOCH
    }

    private fun parseInstantOrNull(raw: String): Instant? {
        val t = raw.trim()
        if (t.isBlank()) return null
        runCatching { return Instant.parse(t) }
        runCatching { return OffsetDateTime.parse(t).toInstant() }
        runCatching { return LocalDateTime.parse(t).toInstant(ZoneOffset.UTC) }
        runCatching { return LocalDate.parse(t).atStartOfDay(ZoneOffset.UTC).toInstant() }
        return null
    }
}
