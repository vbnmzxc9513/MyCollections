package com.mycollections.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mycollections.app.ui.screens.AppNavigation
import com.mycollections.app.ui.theme.MyCollectionsTheme
import com.mycollections.app.ui.viewmodel.ImportExportViewModel
import com.mycollections.app.ui.viewmodel.LibraryViewModel

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_ITEM_ID = "extra_open_item_id"
    }

    private var pendingOpenItemId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        pendingOpenItemId = intent?.getStringExtra(EXTRA_OPEN_ITEM_ID)

        val app = application as MyCollectionsApp
        val libraryViewModel = ViewModelProvider(
            this,
            LibraryViewModel.Factory(app.repository, app.syncManager, app.preferencesStore)
        )[LibraryViewModel::class.java]

        val importExportViewModel = ViewModelProvider(
            this,
            ImportExportViewModel.Factory(app.repository, app.syncManager)
        )[ImportExportViewModel::class.java]

        // Download from Drive on app start if remote copy is newer
        app.syncManager.syncOnAppStart()

        setContent {
            val themeMode by libraryViewModel.themeMode.collectAsStateWithLifecycle()
            MyCollectionsTheme(themeMode = themeMode) {
                AppNavigation(
                    libraryViewModel = libraryViewModel,
                    importExportViewModel = importExportViewModel,
                    themeMode = themeMode,
                    initialItemId = pendingOpenItemId,
                    onInitialItemConsumed = { pendingOpenItemId = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_OPEN_ITEM_ID)?.let { itemId ->
            pendingOpenItemId = itemId
        }
    }
}
