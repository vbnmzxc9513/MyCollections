package com.mycollections.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mycollections.app.data.model.CategoryInfo
import com.mycollections.app.data.model.DateFilterOption
import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.model.SortOrder
import com.mycollections.app.data.model.SyncUiState
import com.mycollections.app.data.model.ThemeMode
import com.mycollections.app.data.model.ViewMode
import com.mycollections.app.data.local.PreferencesStore
import com.mycollections.app.data.repository.CollectionRepository
import com.mycollections.app.data.repository.SaveItemResult
import com.mycollections.app.data.sync.SyncManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

sealed class CategoryFilter {
    data object All : CategoryFilter()
    data object Inbox : CategoryFilter()
    data class Named(val name: String) : CategoryFilter()
}

data class FilterState(
    val searchQuery: String = "",
    val categoryFilter: CategoryFilter = CategoryFilter.All,
    val platformFilter: Platform? = null,
    val tagFilter: String? = null,
    val dateFilter: DateFilterOption = DateFilterOption.ALL,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    val sortOrder: SortOrder = SortOrder.NEWEST_FIRST,
    val viewMode: ViewMode = ViewMode.LIST
) {
    val hasActiveSecondaryFilters: Boolean
        get() = platformFilter != null ||
            tagFilter != null ||
            dateFilter != DateFilterOption.ALL
}

data class LibraryUiState(
    val allItemsCount: Int = 0,
    val inboxCount: Int = 0,
    val filteredItems: List<SavedItem> = emptyList(),
    val categories: List<CategoryInfo> = emptyList(),
    val allTagsWithCounts: List<Pair<String, Int>> = emptyList(),
    val filter: FilterState = FilterState(),
    val isSelectionMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val syncState: SyncUiState = SyncUiState()
)

class LibraryViewModel(
    private val repository: CollectionRepository,
    private val syncManager: SyncManager,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    private val _filter = MutableStateFlow(FilterState())
    private val _selectionMode = MutableStateFlow(false)
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = preferencesStore.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.observeAllItems(),
        repository.observeCategoriesWithCounts(),
        _filter,
        combine(_selectionMode, _selectedIds) { mode, ids -> mode to ids },
        syncManager.syncState
    ) { allItems, categories, filter, selectionPair, sync ->
        val (selectionMode, selectedIds) = selectionPair
        val filtered = applyFilters(allItems, filter)
        val tagsCounts = allItems
            .flatMap { it.tags }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }

        val validSelectedIds = selectedIds.intersect(allItems.map { it.id }.toSet())

        LibraryUiState(
            allItemsCount = allItems.size,
            inboxCount = allItems.count { it.isInInbox },
            filteredItems = filtered,
            categories = categories,
            allTagsWithCounts = tagsCounts,
            filter = filter,
            isSelectionMode = selectionMode,
            selectedIds = validSelectedIds,
            syncState = sync
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun observeItem(id: String): Flow<SavedItem?> = repository.observeItemById(id)

    fun setSearchQuery(query: String) {
        _filter.update { it.copy(searchQuery = query) }
    }

    fun setCategoryFilter(categoryFilter: CategoryFilter) {
        _filter.update { it.copy(categoryFilter = categoryFilter) }
    }

    fun setPlatformFilter(platform: Platform?) {
        _filter.update { it.copy(platformFilter = platform) }
    }

    fun setTagFilter(tag: String?) {
        _filter.update { it.copy(tagFilter = tag) }
    }

    fun setDateFilter(option: DateFilterOption, start: LocalDate? = null, end: LocalDate? = null) {
        _filter.update {
            it.copy(
                dateFilter = option,
                customStartDate = if (option == DateFilterOption.CUSTOM) start else null,
                customEndDate = if (option == DateFilterOption.CUSTOM) end else null
            )
        }
    }

    fun setSortOrder(order: SortOrder) {
        _filter.update { it.copy(sortOrder = order) }
    }

    fun toggleViewMode() {
        _filter.update {
            it.copy(viewMode = if (it.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST)
        }
    }

    fun clearSecondaryFilters() {
        _filter.update {
            it.copy(
                platformFilter = null,
                tagFilter = null,
                dateFilter = DateFilterOption.ALL,
                customStartDate = null,
                customEndDate = null
            )
        }
    }

    fun enterSelectionMode(initialId: String? = null) {
        _selectionMode.value = true
        if (initialId != null) {
            _selectedIds.update { it + initialId }
        }
    }

    fun exitSelectionMode() {
        _selectionMode.value = false
        _selectedIds.value = emptySet()
    }

    fun toggleItemSelection(id: String) {
        _selectedIds.update { current ->
            val next = if (id in current) current - id else current + id
            if (next.isEmpty()) {
                _selectionMode.value = false
            }
            next
        }
    }

    fun selectAllFiltered() {
        val ids = uiState.value.filteredItems.map { it.id }.toSet()
        _selectedIds.value = ids
        if (ids.isNotEmpty()) {
            _selectionMode.value = true
        }
    }

    fun bulkMoveToCategory(categoryName: String) {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.bulkMoveCategory(ids, categoryName)
            val label = categoryName.ifBlank { "收件匣" }
            showMessage("已將 ${ids.size} 筆貼文移至「$label」")
            exitSelectionMode()
        }
    }

    fun bulkAddTags(tags: List<String>) {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty() || tags.isEmpty()) return
        viewModelScope.launch {
            repository.bulkAddTags(ids, tags)
            showMessage("已為 ${ids.size} 筆貼文新增標籤")
            exitSelectionMode()
        }
    }

    fun bulkDeleteSelected() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.bulkDelete(ids)
            showMessage("已刪除 ${ids.size} 筆收藏")
            exitSelectionMode()
        }
    }

    fun saveItem(
        item: SavedItem,
        isNew: Boolean,
        onResult: (SaveItemResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = if (isNew) {
                repository.addItem(item)
            } else {
                repository.updateItem(item)
            }
            if (result is SaveItemResult.Saved) {
                showMessage(if (isNew) "已新增至收藏庫" else "已儲存變更")
            }
            onResult(result)
        }
    }

    fun deleteItem(id: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteItem(id)
            showMessage("已刪除收藏")
            onDone()
        }
    }

    fun createCategory(name: String, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            repository.createCategory(name)
                .onSuccess { showMessage("已新增分類「${name.trim()}」") }
                .onFailure { onError(it.message ?: "新增分類失敗") }
        }
    }

    fun renameCategory(oldName: String, newName: String, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            repository.renameCategory(oldName, newName)
                .onSuccess {
                    // If currently filtering by oldName, switch to newName
                    val currentFilter = _filter.value.categoryFilter
                    if (currentFilter is CategoryFilter.Named && currentFilter.name == oldName) {
                        _filter.update { it.copy(categoryFilter = CategoryFilter.Named(newName.trim())) }
                    }
                    showMessage("已將分類重新命名為「${newName.trim()}」")
                }
                .onFailure { onError(it.message ?: "重新命名失敗") }
        }
    }

    fun deleteCategory(name: String) {
        viewModelScope.launch {
            repository.deleteCategory(name)
            val currentFilter = _filter.value.categoryFilter
            if (currentFilter is CategoryFilter.Named && currentFilter.name == name) {
                _filter.update { it.copy(categoryFilter = CategoryFilter.All) }
            }
            showMessage("已刪除分類「$name」，該分類貼文已移至收件匣")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesStore.setThemeMode(mode)
        }
    }

    fun triggerSyncNow() {
        viewModelScope.launch {
            syncManager.syncNow(forceDownload = true)
                .onSuccess { showMessage(it) }
                .onFailure { showMessage(it.message ?: "同步失敗") }
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }

    private fun applyFilters(items: List<SavedItem>, filter: FilterState): List<SavedItem> {
        val query = filter.searchQuery.trim().lowercase()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val filtered = items.filter { item ->
            // Category filter
            val catMatch = when (val cf = filter.categoryFilter) {
                CategoryFilter.All -> true
                CategoryFilter.Inbox -> item.isInInbox
                is CategoryFilter.Named -> item.category.equals(cf.name, ignoreCase = false)
            }
            if (!catMatch) return@filter false

            // Platform filter
            if (filter.platformFilter != null && item.platform != filter.platformFilter) {
                return@filter false
            }

            // Tag filter
            if (filter.tagFilter != null && item.tags.none { it.equals(filter.tagFilter, ignoreCase = true) }) {
                return@filter false
            }

            // Date filter
            if (filter.dateFilter != DateFilterOption.ALL) {
                val itemDate = parseLocalDate(item.savedAt, zone) ?: return@filter false
                val dateMatch = when (filter.dateFilter) {
                    DateFilterOption.ALL -> true
                    DateFilterOption.TODAY -> itemDate == today
                    DateFilterOption.LAST_7_DAYS -> !itemDate.isBefore(today.minusDays(6))
                    DateFilterOption.LAST_30_DAYS -> !itemDate.isBefore(today.minusDays(29))
                    DateFilterOption.THIS_YEAR -> itemDate.year == today.year
                    DateFilterOption.CUSTOM -> {
                        val afterStart = filter.customStartDate?.let { !itemDate.isBefore(it) } ?: true
                        val beforeEnd = filter.customEndDate?.let { !itemDate.isAfter(it) } ?: true
                        afterStart && beforeEnd
                    }
                }
                if (!dateMatch) return@filter false
            }

            // Full-text search over title, authorName, authorUsername, notes, tags, url, sourceCollection
            if (query.isNotEmpty()) {
                val tokens = query.split(Regex("\\s+")).filter { it.isNotBlank() }
                val searchable = buildString {
                    append(item.title).append(' ')
                    append(item.authorName).append(' ')
                    append(item.authorUsername).append(' ')
                    append(item.notes).append(' ')
                    append(item.tags.joinToString(" ")).append(' ')
                    append(item.url).append(' ')
                    append(item.category).append(' ')
                    append(item.sourceCollection)
                }.lowercase()
                tokens.all { searchable.contains(it) }
            } else {
                true
            }
        }

        return when (filter.sortOrder) {
            SortOrder.NEWEST_FIRST -> filtered.sortedByDescending { it.savedAt }
            SortOrder.OLDEST_FIRST -> filtered.sortedBy { it.savedAt }
            SortOrder.TITLE_ASC -> filtered.sortedBy { it.displayTitle.lowercase() }
        }
    }

    private fun parseLocalDate(raw: String, zone: ZoneId): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        runCatching { return Instant.parse(trimmed).atZone(zone).toLocalDate() }
        runCatching { return OffsetDateTime.parse(trimmed).atZoneSameInstant(zone).toLocalDate() }
        runCatching { return LocalDateTime.parse(trimmed).toLocalDate() }
        runCatching { return LocalDate.parse(trimmed.take(10)) }
        return null
    }

    class Factory(
        private val repository: CollectionRepository,
        private val syncManager: SyncManager,
        private val preferencesStore: PreferencesStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository, syncManager, preferencesStore) as T
        }
    }
}
