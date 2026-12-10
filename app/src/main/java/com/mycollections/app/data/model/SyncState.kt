package com.mycollections.app.data.model

enum class SyncStatus {
    SIGNED_OUT,
    IDLE,
    SYNCING,
    SYNCED,
    PENDING_OFFLINE,
    ERROR
}

data class SyncUiState(
    val status: SyncStatus = SyncStatus.SIGNED_OUT,
    val accountEmail: String? = null,
    val lastSyncAt: String? = null,
    val pendingChanges: Boolean = false,
    val message: String? = null,
    val driveFileId: String? = null
)

enum class ThemeMode(val label: String) {
    SYSTEM("跟隨系統"),
    LIGHT("淺色"),
    DARK("深色")
}

enum class DateFilterOption(val label: String) {
    ALL("全部時間"),
    TODAY("今天"),
    LAST_7_DAYS("近 7 天"),
    LAST_30_DAYS("近 30 天"),
    THIS_YEAR("今年"),
    CUSTOM("自訂區間")
}

enum class SortOrder(val label: String) {
    NEWEST_FIRST("最新儲存"),
    OLDEST_FIRST("最舊優先"),
    TITLE_ASC("標題 A-Z")
}

enum class ViewMode {
    LIST,
    GRID
}
