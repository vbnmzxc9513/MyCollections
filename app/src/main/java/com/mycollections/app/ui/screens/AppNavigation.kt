package com.mycollections.app.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mycollections.app.data.model.ThemeMode
import com.mycollections.app.ui.viewmodel.CategoryFilter
import com.mycollections.app.ui.viewmodel.ImportExportViewModel
import com.mycollections.app.ui.viewmodel.LibraryViewModel

private enum class BottomTab(val route: String, val label: String, val icon: ImageVector) {
    LIBRARY("library", "收藏庫", Icons.Outlined.Bookmarks),
    CATEGORIES("categories", "分類", Icons.Outlined.Folder),
    SYNC("sync", "匯入與同步", Icons.Outlined.CloudSync)
}

@Composable
fun AppNavigation(
    libraryViewModel: LibraryViewModel,
    importExportViewModel: ImportExportViewModel,
    themeMode: ThemeMode,
    initialItemId: String? = null,
    onInitialItemConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarMessage by libraryViewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            libraryViewModel.clearMessage()
        }
    }

    LaunchedEffect(initialItemId) {
        if (!initialItemId.isNullOrBlank()) {
            navController.navigate("detail/$initialItemId")
            onInitialItemConsumed()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in BottomTab.entries.map { it.route }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    BottomTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { navigateToTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BottomTab.LIBRARY.route,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(BottomTab.LIBRARY.route) {
                LibraryScreen(
                    uiState = libraryState,
                    onSearchChange = libraryViewModel::setSearchQuery,
                    onCategoryFilterChange = libraryViewModel::setCategoryFilter,
                    onPlatformFilterChange = libraryViewModel::setPlatformFilter,
                    onTagFilterChange = libraryViewModel::setTagFilter,
                    onDateFilterChange = libraryViewModel::setDateFilter,
                    onSortOrderChange = libraryViewModel::setSortOrder,
                    onToggleViewMode = libraryViewModel::toggleViewMode,
                    onClearSecondaryFilters = libraryViewModel::clearSecondaryFilters,
                    onItemClick = { id ->
                        if (libraryState.isSelectionMode) {
                            libraryViewModel.toggleItemSelection(id)
                        } else {
                            navController.navigate("detail/$id")
                        }
                    },
                    onItemLongClick = { id ->
                        libraryViewModel.enterSelectionMode(id)
                    },
                    onExitSelectionMode = libraryViewModel::exitSelectionMode,
                    onSelectAll = libraryViewModel::selectAllFiltered,
                    onBulkMoveCategory = libraryViewModel::bulkMoveToCategory,
                    onBulkAddTags = libraryViewModel::bulkAddTags,
                    onBulkDelete = libraryViewModel::bulkDeleteSelected,
                    onAddNewClick = { navController.navigate("edit/new") },
                    onSyncPillClick = { navigateToTab(BottomTab.SYNC.route) },
                    onGoToImportClick = { navigateToTab(BottomTab.SYNC.route) }
                )
            }

            composable(BottomTab.CATEGORIES.route) {
                CategoriesScreen(
                    categories = libraryState.categories,
                    inboxCount = libraryState.inboxCount,
                    onOpenInbox = {
                        libraryViewModel.setCategoryFilter(CategoryFilter.Inbox)
                        navigateToTab(BottomTab.LIBRARY.route)
                    },
                    onOpenCategory = { catName ->
                        libraryViewModel.setCategoryFilter(CategoryFilter.Named(catName))
                        navigateToTab(BottomTab.LIBRARY.route)
                    },
                    onCreateCategory = libraryViewModel::createCategory,
                    onRenameCategory = libraryViewModel::renameCategory,
                    onDeleteCategory = libraryViewModel::deleteCategory
                )
            }

            composable(BottomTab.SYNC.route) {
                ImportExportSyncScreen(
                    viewModel = importExportViewModel,
                    themeMode = themeMode,
                    onThemeModeChange = libraryViewModel::setThemeMode
                )
            }

            composable(
                route = "detail/{itemId}",
                arguments = listOf(navArgument("itemId") { type = NavType.StringType })
            ) { entry ->
                val itemId = entry.arguments?.getString("itemId").orEmpty()
                val item by libraryViewModel.observeItem(itemId).collectAsStateWithLifecycle(initialValue = null)

                ItemDetailScreen(
                    item = item,
                    availableCategories = libraryState.categories.map { it.name },
                    onBack = { navController.popBackStack() },
                    onEditClick = { id -> navController.navigate("edit/$id") },
                    onMoveCategory = { id, newCat ->
                        libraryViewModel.enterSelectionMode(id)
                        libraryViewModel.bulkMoveToCategory(newCat)
                    },
                    onDeleteConfirm = { id ->
                        libraryViewModel.deleteItem(id) {
                            navController.popBackStack()
                        }
                    }
                )
            }

            composable(
                route = "edit/{itemId}",
                arguments = listOf(navArgument("itemId") { type = NavType.StringType })
            ) { entry ->
                val rawId = entry.arguments?.getString("itemId").orEmpty()
                val isNew = rawId == "new"
                val existingItem by if (isNew) {
                    remember { kotlinx.coroutines.flow.MutableStateFlow(null) }.collectAsStateWithLifecycle()
                } else {
                    libraryViewModel.observeItem(rawId).collectAsStateWithLifecycle(initialValue = null)
                }

                ItemEditScreen(
                    existingItem = existingItem,
                    availableCategories = libraryState.categories.map { it.name },
                    existingTags = libraryState.allTagsWithCounts.map { it.first },
                    onBack = { navController.popBackStack() },
                    onCreateCategory = libraryViewModel::createCategory,
                    onSave = { item, newFlag, cb ->
                        libraryViewModel.saveItem(item, newFlag, cb)
                    },
                    onOpenExistingDuplicate = { existingId ->
                        navController.popBackStack()
                        navController.navigate("detail/$existingId")
                    }
                )
            }
        }
    }
}
