package com.mycollections.app.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mycollections.app.data.io.ImportPreview
import com.mycollections.app.data.local.BackupEntry
import com.mycollections.app.data.model.SyncUiState
import com.mycollections.app.data.repository.CollectionRepository
import com.mycollections.app.data.repository.ImportExecutionReport
import com.mycollections.app.data.sync.SyncManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportExportUiState(
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val activePreview: ImportPreview? = null,
    val lastImportReport: ImportExecutionReport? = null,
    val backups: List<BackupEntry> = emptyList(),
    val statusBanner: String? = null
)

class ImportExportViewModel(
    private val repository: CollectionRepository,
    val syncManager: SyncManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportExportUiState())
    val uiState: StateFlow<ImportExportUiState> = _uiState.asStateFlow()

    val syncState: StateFlow<SyncUiState> = syncManager.syncState
    val pendingConsentIntent: StateFlow<Intent?> = syncManager.pendingConsentIntent

    init {
        refreshBackups()
    }

    fun previewCsv(csvContent: String, fileName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "正在解析 CSV 並比對重複網址...") }
            val preview = repository.previewCsvImport(csvContent, fileName)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    busyMessage = "",
                    activePreview = preview
                )
            }
        }
    }

    fun previewJson(jsonContent: String, fileName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "正在解析 JSON 並比對重複網址...") }
            val preview = repository.previewJsonImport(jsonContent, fileName)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    busyMessage = "",
                    activePreview = preview
                )
            }
        }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(activePreview = null) }
    }

    fun confirmImport() {
        val preview = _uiState.value.activePreview ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "正在匯入 ${preview.newItems.size} 筆收藏...") }
            val report = repository.executeImport(preview)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    busyMessage = "",
                    activePreview = null,
                    lastImportReport = report,
                    statusBanner = "匯入完成：新增 ${report.importedCount} 筆、略過重複 ${report.skippedDuplicateCount} 筆、錯誤 ${report.errorCount} 筆"
                )
            }
        }
    }

    fun dismissImportReport() {
        _uiState.update { it.copy(lastImportReport = null) }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    suspend fun generateCsvExport(): String = repository.exportCsvString()

    suspend fun generateJsonExport(): String = repository.exportJsonString()

    fun exportCsvToGoogleDrive() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "正在匯出 collections.csv 到 Google 雲端硬碟...") }
            val result = syncManager.exportCsvToDrive()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    busyMessage = "",
                    statusBanner = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { ex -> "匯出失敗：${ex.message}" }
                    )
                )
            }
        }
    }

    fun handleGoogleSignInResult(data: Intent?) {
        viewModelScope.launch {
            syncManager.authManager.handleSignInResult(data)
                .onSuccess { account ->
                    _uiState.update { it.copy(statusBanner = "已登入 ${account.email}，開始同步...") }
                    syncManager.onSignedIn(account.email)
                    refreshBackups()
                }
                .onFailure { ex ->
                    val statusCode = (ex as? com.google.android.gms.common.api.ApiException)?.statusCode
                    val friendlyMsg = when (statusCode) {
                        10 -> "Google 登入失敗（錯誤 10 / DEVELOPER_ERROR）：請確認已在 Google Cloud Console 建立 Android OAuth 2.0 用戶端 ID，且「套件名稱」與下方顯示的「SHA-1」完全一致（設定完成後需等 1～3 分鐘生效）。"
                        12500 -> "Google 登入失敗（錯誤 12500）：請確認 Google Cloud Console 的「OAuth 同意畫面」已設定並將您的 Gmail 加入「測試使用者」。"
                        12501 -> "已取消 Google 登入。"
                        7 -> "目前無網路連線，請確認網路後再試。"
                        else -> "Google 登入未完成（${ex.localizedMessage ?: "未知錯誤"}）"
                    }
                    _uiState.update { it.copy(statusBanner = friendlyMsg) }
                }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            syncManager.signOut()
            _uiState.update { it.copy(statusBanner = "已登出 Google 帳號（本機資料已完整保留）") }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            val result = syncManager.syncNow(forceDownload = true)
            refreshBackups()
            _uiState.update {
                it.copy(
                    statusBanner = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { ex -> ex.message ?: "同步失敗" }
                    )
                )
            }
        }
    }

    fun refreshBackups() {
        viewModelScope.launch {
            val entries = repository.listLocalBackups()
            _uiState.update { it.copy(backups = entries) }
        }
    }

    fun restoreBackup(entry: BackupEntry) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "正在從本機備份還原...") }
            val count = repository.restoreBackup(entry.absolutePath)
            refreshBackups()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    busyMessage = "",
                    statusBanner = "已從備份還原 $count 筆收藏（還原前已自動建立安全備份）"
                )
            }
        }
    }

    class Factory(
        private val repository: CollectionRepository,
        private val syncManager: SyncManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ImportExportViewModel(repository, syncManager) as T
        }
    }
}
