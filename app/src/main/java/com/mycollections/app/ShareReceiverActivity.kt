package com.mycollections.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mycollections.app.ui.screens.ShareImportScreen
import com.mycollections.app.ui.theme.MyCollectionsTheme
import com.mycollections.app.ui.viewmodel.ShareViewModel

/**
 * Receives Android ACTION_SEND (text/plain) intents shared from Facebook, Instagram, or Threads.
 * Resolves redirects, fetches best-effort metadata, dedupes against Room, suggests a category,
 * and saves to Inbox (or confirmed category) with offline-first Drive queueing.
 */
class ShareReceiverActivity : ComponentActivity() {

    private lateinit var shareViewModel: ShareViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as MyCollectionsApp
        shareViewModel = ViewModelProvider(
            this,
            ShareViewModel.Factory(app.repository, app.linkMetadataFetcher)
        )[ShareViewModel::class.java]

        handleShareIntent(intent)

        setContent {
            val themeMode by app.preferencesStore.themeMode.collectAsStateWithLifecycle(
                initialValue = com.mycollections.app.data.model.ThemeMode.SYSTEM
            )
            val uiState by shareViewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.savedSuccess) {
                if (uiState.savedSuccess) {
                    val dest = uiState.selectedCategory.ifBlank { "收件匣" }
                    Toast.makeText(
                        this@ShareReceiverActivity,
                        "已儲存至「$dest」",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                }
            }

            MyCollectionsTheme(themeMode = themeMode) {
                ShareImportScreen(
                    uiState = uiState,
                    onUrlChange = shareViewModel::updateUrl,
                    onPlatformChange = shareViewModel::updatePlatform,
                    onTitleChange = shareViewModel::updateTitle,
                    onAuthorNameChange = shareViewModel::updateAuthorName,
                    onAuthorUsernameChange = shareViewModel::updateAuthorUsername,
                    onCategorySelect = shareViewModel::selectCategory,
                    onApplySuggestedCategory = shareViewModel::applySuggestedCategory,
                    onTagsChange = shareViewModel::updateTagsText,
                    onNotesChange = shareViewModel::updateNotes,
                    onSave = shareViewModel::save,
                    onOpenExistingItem = { existingId ->
                        val openIntent = Intent(this@ShareReceiverActivity, MainActivity::class.java).apply {
                            putExtra(MainActivity.EXTRA_OPEN_ITEM_ID, existingId)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        startActivity(openIntent)
                        finish()
                    },
                    onCancel = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            shareViewModel.processSharedText(sharedText, sharedSubject)
        } else {
            shareViewModel.processSharedText(null, null)
        }
    }
}
