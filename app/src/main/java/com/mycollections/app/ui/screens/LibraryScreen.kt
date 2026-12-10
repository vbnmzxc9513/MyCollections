package com.mycollections.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mycollections.app.data.model.DateFilterOption
import com.mycollections.app.data.model.DefaultCategories
import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SortOrder
import com.mycollections.app.data.model.ViewMode
import com.mycollections.app.ui.components.BulkAddTagsDialog
import com.mycollections.app.ui.components.BulkMoveCategoryDialog
import com.mycollections.app.ui.components.ConfirmDeleteItemsDialog
import com.mycollections.app.ui.components.SavedItemGridCard
import com.mycollections.app.ui.components.SavedItemListCard
import com.mycollections.app.ui.components.SyncStatusPill
import com.mycollections.app.ui.viewmodel.CategoryFilter
import com.mycollections.app.ui.viewmodel.LibraryUiState
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onSearchChange: (String) -> Unit,
    onCategoryFilterChange: (CategoryFilter) -> Unit,
    onPlatformFilterChange: (Platform?) -> Unit,
    onTagFilterChange: (String?) -> Unit,
    onDateFilterChange: (DateFilterOption, java.time.LocalDate?, java.time.LocalDate?) -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onToggleViewMode: () -> Unit,
    onClearSecondaryFilters: () -> Unit,
    onItemClick: (String) -> Unit,
    onItemLongClick: (String) -> Unit,
    onExitSelectionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onBulkMoveCategory: (String) -> Unit,
    onBulkAddTags: (List<String>) -> Unit,
    onBulkDelete: () -> Unit,
    onAddNewClick: () -> Unit,
    onSyncPillClick: () -> Unit,
    onGoToImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPlatformMenu by remember { mutableStateOf(false) }
    var showTagMenu by remember { mutableStateOf(false) }
    var showDateMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCustomDatePicker by remember { mutableStateOf(false) }

    var showBulkMoveDialog by remember { mutableStateOf(false) }
    var showBulkTagDialog by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }

    // Order quick chips: 羽球 / 健身 / 滑雪 / 福岡 / 美食 first, then remaining categories
    val orderedCategories = remember(uiState.categories) {
        val quickSet = DefaultCategories.QUICK_CHIPS
        val priority = quickSet.filter { q -> uiState.categories.any { it.name == q } }
        val others = uiState.categories.map { it.name }.filter { it !in quickSet }
        priority + others
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (uiState.isSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    navigationIcon = {
                        IconButton(onClick = onExitSelectionMode) {
                            Icon(Icons.Outlined.Close, contentDescription = "取消選取")
                        }
                    },
                    title = {
                        Text(
                            text = "已選取 ${uiState.selectedIds.size} 筆",
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    actions = {
                        IconButton(onClick = onSelectAll) {
                            Icon(Icons.Outlined.SelectAll, contentDescription = "全選")
                        }
                        IconButton(
                            onClick = { showBulkMoveDialog = true },
                            enabled = uiState.selectedIds.isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = "移動分類")
                        }
                        IconButton(
                            onClick = { showBulkTagDialog = true },
                            enabled = uiState.selectedIds.isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = "批次加標籤")
                        }
                        IconButton(
                            onClick = { showBulkDeleteDialog = true },
                            enabled = uiState.selectedIds.isNotEmpty()
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "批次刪除",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "我的收藏庫",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "共 ${uiState.allItemsCount} 筆收藏",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        SyncStatusPill(
                            syncState = uiState.syncState,
                            onClick = onSyncPillClick,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        IconButton(onClick = onToggleViewMode) {
                            Icon(
                                imageVector = if (uiState.filter.viewMode == ViewMode.LIST) {
                                    Icons.Outlined.GridView
                                } else {
                                    Icons.AutoMirrored.Outlined.ViewList
                                },
                                contentDescription = if (uiState.filter.viewMode == ViewMode.LIST) {
                                    "切換格狀檢視"
                                } else {
                                    "切換清單檢視"
                                }
                            )
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!uiState.isSelectionMode) {
                FloatingActionButton(onClick = onAddNewClick) {
                    Icon(Icons.Outlined.Add, contentDescription = "新增收藏")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search bar
            OutlinedTextField(
                value = uiState.filter.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("搜尋標題、作者、備註、標籤、網址...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.filter.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "清除搜尋")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            // Primary Category filter chips: All, Inbox, 羽球 / 健身 / 滑雪 / 福岡 / 美食 + others
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = uiState.filter.categoryFilter is CategoryFilter.All,
                        onClick = { onCategoryFilterChange(CategoryFilter.All) },
                        label = { Text("全部") }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.filter.categoryFilter is CategoryFilter.Inbox,
                        onClick = { onCategoryFilterChange(CategoryFilter.Inbox) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Inbox,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(if (uiState.inboxCount > 0) "收件匣 (${uiState.inboxCount})" else "收件匣")
                        }
                    )
                }
                items(orderedCategories) { catName ->
                    val selected = uiState.filter.categoryFilter is CategoryFilter.Named &&
                        uiState.filter.categoryFilter.name == catName
                    FilterChip(
                        selected = selected,
                        onClick = { onCategoryFilterChange(CategoryFilter.Named(catName)) },
                        label = { Text(catName) }
                    )
                }
            }

            // Secondary filters row: Platform, Tag, Date, Sort
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Platform filter
                item {
                    Box {
                        FilterChip(
                            selected = uiState.filter.platformFilter != null,
                            onClick = { showPlatformMenu = true },
                            leadingIcon = {
                                Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(uiState.filter.platformFilter?.displayName ?: "平台")
                            }
                        )
                        DropdownMenu(
                            expanded = showPlatformMenu,
                            onDismissRequest = { showPlatformMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("全部平台") },
                                onClick = {
                                    onPlatformFilterChange(null)
                                    showPlatformMenu = false
                                }
                            )
                            Platform.entries.forEach { platform ->
                                DropdownMenuItem(
                                    text = { Text(platform.displayName) },
                                    onClick = {
                                        onPlatformFilterChange(platform)
                                        showPlatformMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Tag filter
                item {
                    Box {
                        FilterChip(
                            selected = uiState.filter.tagFilter != null,
                            onClick = { showTagMenu = true },
                            leadingIcon = {
                                Icon(Icons.Outlined.Tag, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(uiState.filter.tagFilter?.let { "#$it" } ?: "標籤")
                            }
                        )
                        DropdownMenu(
                            expanded = showTagMenu,
                            onDismissRequest = { showTagMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("全部標籤") },
                                onClick = {
                                    onTagFilterChange(null)
                                    showTagMenu = false
                                }
                            )
                            if (uiState.allTagsWithCounts.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("尚無標籤") },
                                    enabled = false,
                                    onClick = {}
                                )
                            } else {
                                uiState.allTagsWithCounts.take(30).forEach { (tag, count) ->
                                    DropdownMenuItem(
                                        text = { Text("#$tag ($count)") },
                                        onClick = {
                                            onTagFilterChange(tag)
                                            showTagMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Date filter
                item {
                    Box {
                        val dateLabel = if (uiState.filter.dateFilter == DateFilterOption.CUSTOM &&
                            uiState.filter.customStartDate != null && uiState.filter.customEndDate != null
                        ) {
                            "${uiState.filter.customStartDate} ~ ${uiState.filter.customEndDate}"
                        } else {
                            uiState.filter.dateFilter.label
                        }
                        FilterChip(
                            selected = uiState.filter.dateFilter != DateFilterOption.ALL,
                            onClick = { showDateMenu = true },
                            leadingIcon = {
                                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(dateLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        )
                        DropdownMenu(
                            expanded = showDateMenu,
                            onDismissRequest = { showDateMenu = false }
                        ) {
                            DateFilterOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        showDateMenu = false
                                        if (option == DateFilterOption.CUSTOM) {
                                            showCustomDatePicker = true
                                        } else {
                                            onDateFilterChange(option, null, null)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Sort order
                item {
                    Box {
                        FilterChip(
                            selected = uiState.filter.sortOrder != SortOrder.NEWEST_FIRST,
                            onClick = { showSortMenu = true },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(uiState.filter.sortOrder.label) }
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = {
                                        onSortOrderChange(order)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (uiState.filter.hasActiveSecondaryFilters) {
                    item {
                        TextButton(onClick = onClearSecondaryFilters) {
                            Text("清除篩選")
                        }
                    }
                }
            }

            // Result summary line
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "顯示 ${uiState.filteredItems.size} 筆結果",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!uiState.isSelectionMode && uiState.filteredItems.isNotEmpty()) {
                    Text(
                        text = "長按項目可批次選取",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }

            // Content: Empty State, List View, or Grid View
            if (uiState.filteredItems.isEmpty()) {
                LibraryEmptyState(
                    hasAnyItems = uiState.allItemsCount > 0,
                    onImportClick = onGoToImportClick,
                    onAddClick = onAddNewClick,
                    onClearFilters = {
                        onSearchChange("")
                        onCategoryFilterChange(CategoryFilter.All)
                        onClearSecondaryFilters()
                    }
                )
            } else if (uiState.filter.viewMode == ViewMode.LIST) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.filteredItems, key = { it.id }) { item ->
                        SavedItemListCard(
                            item = item,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = item.id in uiState.selectedIds,
                            onClick = { onItemClick(item.id) },
                            onLongClick = { onItemLongClick(item.id) }
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.filteredItems, key = { it.id }) { item ->
                        SavedItemGridCard(
                            item = item,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = item.id in uiState.selectedIds,
                            onClick = { onItemClick(item.id) },
                            onLongClick = { onItemLongClick(item.id) }
                        )
                    }
                }
            }
        }
    }

    // Custom Date Range Picker
    if (showCustomDatePicker) {
        val rangeState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showCustomDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = rangeState.selectedStartDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        val end = rangeState.selectedEndDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        if (start != null || end != null) {
                            onDateFilterChange(DateFilterOption.CUSTOM, start, end ?: start)
                        }
                        showCustomDatePicker = false
                    }
                ) { Text("套用") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDatePicker = false }) { Text("取消") }
            }
        ) {
            DateRangePicker(
                state = rangeState,
                modifier = Modifier.height(420.dp)
            )
        }
    }

    if (showBulkMoveDialog) {
        BulkMoveCategoryDialog(
            selectedCount = uiState.selectedIds.size,
            categories = uiState.categories.map { it.name },
            onDismiss = { showBulkMoveDialog = false },
            onConfirm = { target ->
                showBulkMoveDialog = false
                onBulkMoveCategory(target)
            }
        )
    }

    if (showBulkTagDialog) {
        BulkAddTagsDialog(
            selectedCount = uiState.selectedIds.size,
            onDismiss = { showBulkTagDialog = false },
            onConfirm = { tags ->
                showBulkTagDialog = false
                onBulkAddTags(tags)
            }
        )
    }

    if (showBulkDeleteDialog) {
        ConfirmDeleteItemsDialog(
            count = uiState.selectedIds.size,
            onDismiss = { showBulkDeleteDialog = false },
            onConfirm = {
                showBulkDeleteDialog = false
                onBulkDelete()
            }
        )
    }
}

@Composable
private fun LibraryEmptyState(
    hasAnyItems: Boolean,
    onImportClick: () -> Unit,
    onAddClick: () -> Unit,
    onClearFilters: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Bookmarks,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (hasAnyItems) "沒有符合條件的收藏" else "收藏庫還是空的",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasAnyItems) {
                "嘗試調整搜尋關鍵字或清除篩選條件。"
            } else {
                "您可以匯入舊的 CSV 收藏清單，或直接從 Facebook、Instagram、Threads 點擊「分享」加入新貼文。"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))
        if (hasAnyItems) {
            OutlinedButton(onClick = onClearFilters) {
                Text("清除所有篩選")
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onImportClick) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("匯入 CSV")
                }
                OutlinedButton(onClick = onAddClick) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("手動新增")
                }
            }
        }
    }
}
