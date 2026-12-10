package com.mycollections.app.data.local

import android.content.Context
import com.mycollections.app.data.io.JsonCodec
import com.mycollections.app.data.model.SavedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class BackupEntry(
    val fileName: String,
    val absolutePath: String,
    val createdAtLabel: String,
    val sizeBytes: Long
)

/**
 * Keeps timestamped local JSON backups before any Drive overwrite or restore operation.
 */
class LocalBackupManager(context: Context) {

    private val backupsDir: File = File(context.filesDir, "backups").apply { mkdirs() }

    private val fileTimestampFormatter = DateTimeFormatter
        .ofPattern("yyyyMMdd_HHmmss_SSS")
        .withZone(ZoneId.systemDefault())

    private val displayFormatter = DateTimeFormatter
        .ofPattern("yyyy/MM/dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())

    suspend fun createBackup(items: List<SavedItem>, reason: String = "sync"): File =
        withContext(Dispatchers.IO) {
            backupsDir.mkdirs()
            val ts = fileTimestampFormatter.format(Instant.now())
            val safeReason = reason.replace(Regex("[^a-zA-Z0-9_-]"), "")
            val file = File(backupsDir, "collections_${safeReason}_$ts.json")
            file.writeText(JsonCodec.encodeItems(items), Charsets.UTF_8)
            pruneOldBackups(maxKeep = 20)
            file
        }

    suspend fun listBackups(): List<BackupEntry> = withContext(Dispatchers.IO) {
        backupsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                BackupEntry(
                    fileName = file.name,
                    absolutePath = file.absolutePath,
                    createdAtLabel = displayFormatter.format(Instant.ofEpochMilli(file.lastModified())),
                    sizeBytes = file.length()
                )
            }
            ?: emptyList()
    }

    suspend fun readBackup(absolutePath: String): List<SavedItem> = withContext(Dispatchers.IO) {
        val file = File(absolutePath)
        if (!file.exists()) return@withContext emptyList()
        JsonCodec.decodeItems(file.readText(Charsets.UTF_8))
    }

    private fun pruneOldBackups(maxKeep: Int) {
        val files = backupsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        files.drop(maxKeep).forEach { runCatching { it.delete() } }
    }
}
