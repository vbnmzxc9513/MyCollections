package com.mycollections.app.data.sync

import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.mycollections.app.data.io.CsvCodec
import com.mycollections.app.data.io.JsonCodec
import com.mycollections.app.data.local.AppDatabase
import com.mycollections.app.data.local.CategoryEntity
import com.mycollections.app.data.local.LocalBackupManager
import com.mycollections.app.data.local.PreferencesStore
import com.mycollections.app.data.local.SavedItemEntity
import com.mycollections.app.data.model.SyncStatus
import com.mycollections.app.data.model.SyncUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Coordinates offline-first local storage with Google Drive (My Drive/MyCollections/collections.json).
 * - Saves a local backup copy before any overwrite from Drive.
 * - Uses last-write-wins by updatedAt and never silently deletes items.
 * - Queues sync via WorkManager whenever offline or Drive is unavailable.
 */
class SyncManager(
    private val context: Context,
    private val database: AppDatabase,
    private val preferencesStore: PreferencesStore,
    private val backupManager: LocalBackupManager,
    val authManager: GoogleAuthManager,
    private val driveApi: GoogleDriveApi = GoogleDriveApi()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _pendingConsentIntent = MutableStateFlow<Intent?>(null)
    val pendingConsentIntent: StateFlow<Intent?> = _pendingConsentIntent.asStateFlow()

    init {
        scope.launch {
            refreshSignedInState()
        }
    }

    suspend fun refreshSignedInState() {
        val account = authManager.getLastSignedInAccount()
        val lastSync = preferencesStore.getLastSyncAt()
        val pending = preferencesStore.isPendingSync()
        val fileId = preferencesStore.getDriveJsonFileId()

        if (account == null) {
            preferencesStore.setAccountEmail(null)
            _syncState.value = SyncUiState(
                status = SyncStatus.SIGNED_OUT,
                accountEmail = null,
                lastSyncAt = lastSync,
                pendingChanges = pending,
                message = "尚未登入 Google 帳號（本機離線運作中）",
                driveFileId = null
            )
        } else {
            preferencesStore.setAccountEmail(account.email)
            _syncState.value = SyncUiState(
                status = if (pending) SyncStatus.PENDING_OFFLINE else SyncStatus.SYNCED,
                accountEmail = account.email,
                lastSyncAt = lastSync,
                pendingChanges = pending,
                message = if (pending) "有待同步的變更" else "已連線至 Google 雲端硬碟",
                driveFileId = fileId
            )
        }
    }

    fun clearPendingConsentIntent() {
        _pendingConsentIntent.value = null
    }

    suspend fun onSignedIn(email: String?) {
        preferencesStore.setAccountEmail(email)
        refreshSignedInState()
        syncNow(forceDownload = true)
    }

    suspend fun signOut() {
        authManager.signOut()
        preferencesStore.setAccountEmail(null)
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        refreshSignedInState()
    }

    /**
     * Called on every local write (add, edit, move, delete, import).
     * Marks changes as queued and immediately attempts background upload; falls back to WorkManager when offline.
     */
    fun notifyLocalChange() {
        scope.launch {
            preferencesStore.setPendingSync(true)
            enqueueBackgroundSyncWorker()

            val email = authManager.getSignedInEmail()
            if (email == null) {
                _syncState.value = _syncState.value.copy(
                    status = SyncStatus.SIGNED_OUT,
                    pendingChanges = true,
                    message = "變更已儲存在本機（登入 Google 即可同步）"
                )
                return@launch
            }

            _syncState.value = _syncState.value.copy(
                status = SyncStatus.PENDING_OFFLINE,
                pendingChanges = true,
                message = "正在準備上傳變更至 Google 雲端硬碟..."
            )
            syncNow(forceDownload = false)
        }
    }

    /**
     * Called on app start: downloads from Drive if the remote file is newer or if local changes are pending.
     */
    fun syncOnAppStart() {
        scope.launch {
            if (authManager.getLastSignedInAccount() == null) {
                refreshSignedInState()
                return@launch
            }
            syncNow(forceDownload = false)
        }
    }

    suspend fun syncNow(forceDownload: Boolean = true): Result<String> = syncMutex.withLock {
        val email = authManager.getSignedInEmail()
        if (email == null) {
            refreshSignedInState()
            return@withLock Result.failure(IllegalStateException("尚未登入 Google 帳號"))
        }

        _syncState.value = _syncState.value.copy(
            status = SyncStatus.SYNCING,
            accountEmail = email,
            message = "正在與 Google 雲端硬碟同步..."
        )

        val tokenResult = authManager.getAccessToken()
        val accessToken = when (tokenResult) {
            is TokenResult.Success -> tokenResult.accessToken
            is TokenResult.NeedsConsent -> {
                _pendingConsentIntent.value = tokenResult.consentIntent
                _syncState.value = _syncState.value.copy(
                    status = SyncStatus.ERROR,
                    message = "需要授權存取 Google 雲端硬碟"
                )
                return@withLock Result.failure(IllegalStateException("需要授權存取 Google 雲端硬碟"))
            }
            is TokenResult.SignedOut -> {
                refreshSignedInState()
                return@withLock Result.failure(IllegalStateException("尚未登入 Google 帳號"))
            }
            is TokenResult.Error -> {
                markOfflinePending(tokenResult.message)
                return@withLock Result.failure(IOException(tokenResult.message))
            }
        }

        return@withLock try {
            val summary = executeSyncWithRetry(accessToken, forceDownload)
            Result.success(summary)
        } catch (ex: Exception) {
            val pending = preferencesStore.isPendingSync()
            if (ex is IOException && ex !is DriveApiException) {
                markOfflinePending("無法連線至 Google 雲端硬碟，已加入離線同步佇列")
            } else {
                _syncState.value = _syncState.value.copy(
                    status = if (pending) SyncStatus.PENDING_OFFLINE else SyncStatus.ERROR,
                    pendingChanges = pending,
                    message = ex.localizedMessage ?: "同步發生錯誤"
                )
                if (pending) enqueueBackgroundSyncWorker()
            }
            Result.failure(ex)
        }
    }

    suspend fun exportCsvToDrive(): Result<String> = syncMutex.withLock {
        val email = authManager.getSignedInEmail()
            ?: return@withLock Result.failure(IllegalStateException("請先登入 Google 帳號"))

        val tokenResult = authManager.getAccessToken()
        val token = when (tokenResult) {
            is TokenResult.Success -> tokenResult.accessToken
            is TokenResult.NeedsConsent -> {
                _pendingConsentIntent.value = tokenResult.consentIntent
                return@withLock Result.failure(IllegalStateException("需要授權 Google 雲端硬碟"))
            }
            is TokenResult.Error -> return@withLock Result.failure(IOException(tokenResult.message))
            TokenResult.SignedOut -> return@withLock Result.failure(IllegalStateException("尚未登入 Google 帳號"))
        }

        return@withLock runCatching {
            val items = database.savedItemDao().getAll().map { it.toDomain() }
            val csvContent = CsvCodec.exportCsv(items)
            withValidToken(token) { activeToken ->
                val folderId = driveApi.findOrCreateMyCollectionsFolder(activeToken)
                val existingCsv = driveApi.findFileInFolder(activeToken, folderId, GoogleDriveApi.CSV_FILE_NAME)
                driveApi.uploadTextFile(
                    accessToken = activeToken,
                    folderId = folderId,
                    existingFileId = existingCsv?.id,
                    fileName = GoogleDriveApi.CSV_FILE_NAME,
                    mimeType = "text/csv; charset=utf-8",
                    content = csvContent
                )
            }
            "已匯出 ${items.size} 筆至 My Drive/MyCollections/collections.csv（$email）"
        }
    }

    private suspend fun executeSyncWithRetry(initialToken: String, forceDownload: Boolean): String {
        return withValidToken(initialToken) { token ->
            val folderId = driveApi.findOrCreateMyCollectionsFolder(token)
            val remoteMeta = driveApi.findFileInFolder(token, folderId, GoogleDriveApi.JSON_FILE_NAME)

            val localEntities = database.savedItemDao().getAll()
            val localItems = localEntities.map { it.toDomain() }
            val localTombstones = database.deletedItemDao().getAll()
            val pendingLocal = preferencesStore.isPendingSync()
            val lastDriveModified = preferencesStore.getLastDriveModifiedTime()

            val remoteIsNewer = remoteMeta?.modifiedTime != null &&
                (lastDriveModified == null || remoteMeta.modifiedTime > lastDriveModified)

            val finalMeta: DriveFileMeta?
            val summaryMessage: String

            if (remoteMeta == null) {
                // First time: create My Drive/MyCollections/collections.json
                val payload = JsonCodec.encodeItems(localItems)
                finalMeta = driveApi.uploadTextFile(
                    accessToken = token,
                    folderId = folderId,
                    existingFileId = null,
                    fileName = GoogleDriveApi.JSON_FILE_NAME,
                    mimeType = "application/json; charset=utf-8",
                    content = payload
                )
                summaryMessage = "已建立雲端檔案並上傳 ${localItems.size} 筆收藏"
            } else if (forceDownload || remoteIsNewer || pendingLocal) {
                // Download remote and perform safe LWW merge
                val remoteJson = driveApi.downloadFileText(token, remoteMeta.id)
                val remoteItems = if (remoteJson.isBlank()) {
                    emptyList()
                } else {
                    JsonCodec.decodeItems(remoteJson)
                }

                val mergeResult = SyncMerger.merge(
                    localItems = localItems,
                    remoteItems = remoteItems,
                    localTombstones = localTombstones
                )

                if (mergeResult.localChanged) {
                    // Mandatory local backup before overwriting local DB
                    backupManager.createBackup(localItems, reason = "pre_drive_sync")

                    database.withTransaction {
                        val mergedEntities = mergeResult.mergedItems.map { SavedItemEntity.fromDomain(it) }
                        database.savedItemDao().upsertAll(mergedEntities)

                        // Ensure categories referenced by remote items exist locally
                        val newCats = mergeResult.mergedItems
                            .map { it.category.trim() }
                            .filter { it.isNotBlank() }
                            .distinct()
                        var nextOrder = database.categoryDao().maxSortOrder() + 1
                        for (cat in newCats) {
                            if (!database.categoryDao().exists(cat)) {
                                database.categoryDao().insertIgnore(CategoryEntity(cat, nextOrder++))
                            }
                        }

                        if (mergeResult.tombstonesToClear.isNotEmpty()) {
                            database.deletedItemDao().clearByIds(mergeResult.tombstonesToClear)
                        }
                    }
                }

                if (mergeResult.remoteNeedsUpload || pendingLocal) {
                    val payload = JsonCodec.encodeItems(mergeResult.mergedItems)
                    finalMeta = driveApi.uploadTextFile(
                        accessToken = token,
                        folderId = folderId,
                        existingFileId = remoteMeta.id,
                        fileName = GoogleDriveApi.JSON_FILE_NAME,
                        mimeType = "application/json; charset=utf-8",
                        content = payload
                    )
                    summaryMessage = buildString {
                        append("同步完成（共 ${mergeResult.mergedItems.size} 筆")
                        if (mergeResult.addedFromRemoteCount > 0) {
                            append("，雲端新增 ${mergeResult.addedFromRemoteCount} 筆")
                        }
                        if (mergeResult.updatedFromRemoteCount > 0) {
                            append("，更新 ${mergeResult.updatedFromRemoteCount} 筆")
                        }
                        append("）")
                    }
                } else {
                    finalMeta = remoteMeta
                    summaryMessage = if (mergeResult.localChanged) {
                        "已從雲端更新（新增 ${mergeResult.addedFromRemoteCount}、更新 ${mergeResult.updatedFromRemoteCount} 筆）"
                    } else {
                        "已是最新狀態（共 ${mergeResult.mergedItems.size} 筆）"
                    }
                }
            } else {
                finalMeta = remoteMeta
                summaryMessage = "已是最新狀態（共 ${localItems.size} 筆）"
            }

            val nowIso = Instant.now().toString()
            preferencesStore.recordSyncSuccess(
                syncTimeIso = nowIso,
                folderId = folderId,
                jsonFileId = finalMeta.id,
                driveModifiedTime = finalMeta.modifiedTime
            )

            _syncState.value = SyncUiState(
                status = SyncStatus.SYNCED,
                accountEmail = authManager.getSignedInEmail(),
                lastSyncAt = nowIso,
                pendingChanges = false,
                message = summaryMessage,
                driveFileId = finalMeta.id
            )
            summaryMessage
        }
    }

    private suspend fun <T> withValidToken(initialToken: String, block: suspend (String) -> T): T {
        return try {
            block(initialToken)
        } catch (_: DriveAuthExpiredException) {
            authManager.invalidateToken(initialToken)
            val refreshed = authManager.getAccessToken(forceRefresh = true)
            if (refreshed is TokenResult.Success) {
                block(refreshed.accessToken)
            } else {
                throw IOException("Google 授權已過期，請重新登入")
            }
        }
    }

    private fun markOfflinePending(reason: String) {
        enqueueBackgroundSyncWorker()
        _syncState.value = _syncState.value.copy(
            status = SyncStatus.PENDING_OFFLINE,
            pendingChanges = true,
            message = reason
        )
    }

    private fun enqueueBackgroundSyncWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    companion object {
        private const val WORK_NAME = "my_collections_drive_sync"
    }
}
