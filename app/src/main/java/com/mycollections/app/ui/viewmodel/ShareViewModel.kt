package com.mycollections.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.repository.CollectionRepository
import com.mycollections.app.data.repository.SaveItemResult
import com.mycollections.app.data.share.CategorySuggester
import com.mycollections.app.data.share.LinkMetadataFetcher
import com.mycollections.app.data.share.UrlNormalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

data class ShareUiState(
    val isResolving: Boolean = true,
    val errorMessage: String? = null,
    val url: String = "",
    val platform: Platform = Platform.FACEBOOK,
    val platformAutoDetected: Boolean = false,
    val title: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val thumbnailUrl: String = "",
    val selectedCategory: String = "", // Unset by default -> Inbox
    val suggestedCategory: String? = null,
    val tagsText: String = "",
    val notes: String = "",
    val availableCategories: List<String> = emptyList(),
    val metadataFetched: Boolean = false,
    val duplicateExistingItem: SavedItem? = null,
    val savedSuccess: Boolean = false
)

class ShareViewModel(
    private val repository: CollectionRepository,
    private val metadataFetcher: LinkMetadataFetcher
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShareUiState())
    val uiState: StateFlow<ShareUiState> = _uiState.asStateFlow()

    fun processSharedText(sharedText: String?, sharedSubject: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isResolving = true, errorMessage = null, duplicateExistingItem = null) }

            val categories = repository.getAllCategoryNames()
            val extractedUrl = UrlNormalizer.extractFirstUrl(sharedText)
                ?: UrlNormalizer.extractFirstUrl(sharedSubject)

            if (extractedUrl == null) {
                _uiState.update {
                    it.copy(
                        isResolving = false,
                        availableCategories = categories,
                        errorMessage = "在分享內容中找不到有效的貼文網址，您仍可手動貼上網址儲存。"
                    )
                }
                return@launch
            }

            // Follow redirects (handles fb.watch, facebook.com/share/..., instagr.am, etc.) and fetch OG metadata
            val fetched = metadataFetcher.fetch(
                rawUrl = extractedUrl,
                sharedSubject = sharedSubject,
                sharedText = sharedText
            )

            // Deduplicate AFTER resolving redirects to canonical URL
            val existing = repository.findByUrl(fetched.canonicalUrl)
            val suggested = CategorySuggester.suggest(
                title = fetched.title,
                authorName = fetched.authorName,
                authorUsername = fetched.authorUsername,
                url = fetched.canonicalUrl,
                availableCategories = categories
            )

            _uiState.update {
                it.copy(
                    isResolving = false,
                    url = fetched.canonicalUrl,
                    platform = fetched.platform ?: Platform.FACEBOOK,
                    platformAutoDetected = fetched.platform != null,
                    title = fetched.title,
                    authorName = fetched.authorName,
                    authorUsername = fetched.authorUsername,
                    thumbnailUrl = fetched.thumbnailUrl,
                    selectedCategory = "", // Always starts in Inbox; user confirms or picks suggestion
                    suggestedCategory = suggested,
                    availableCategories = categories,
                    metadataFetched = fetched.metadataFetched,
                    duplicateExistingItem = existing
                )
            }
        }
    }

    fun updateUrl(value: String) {
        val detected = UrlNormalizer.detectPlatform(value)
        _uiState.update {
            it.copy(
                url = value,
                platform = detected ?: it.platform,
                platformAutoDetected = detected != null,
                errorMessage = null
            )
        }
    }

    fun updatePlatform(platform: Platform) {
        _uiState.update { it.copy(platform = platform) }
    }

    fun updateTitle(value: String) {
        _uiState.update { state ->
            val nextSuggestion = CategorySuggester.suggest(
                title = value,
                authorName = state.authorName,
                authorUsername = state.authorUsername,
                notes = state.notes,
                url = state.url,
                availableCategories = state.availableCategories
            )
            state.copy(title = value, suggestedCategory = nextSuggestion)
        }
    }

    fun updateAuthorName(value: String) {
        _uiState.update { it.copy(authorName = value) }
    }

    fun updateAuthorUsername(value: String) {
        _uiState.update { it.copy(authorUsername = value.removePrefix("@")) }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun applySuggestedCategory() {
        val suggested = _uiState.value.suggestedCategory ?: return
        _uiState.update { it.copy(selectedCategory = suggested) }
    }

    fun updateTagsText(value: String) {
        _uiState.update { it.copy(tagsText = value) }
    }

    fun updateNotes(value: String) {
        _uiState.update { it.copy(notes = value) }
    }

    fun save() {
        val state = _uiState.value
        val tags = state.tagsText
            .split(';', ',', '，', ' ')
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
            .distinct()

        val nowIso = Instant.now().toString()
        val item = SavedItem(
            title = state.title.trim(),
            platform = state.platform,
            authorName = state.authorName.trim(),
            authorUsername = state.authorUsername.trim().removePrefix("@"),
            url = state.url.trim(),
            savedAt = nowIso,
            category = state.selectedCategory.trim(),
            tags = tags,
            notes = state.notes.trim(),
            thumbnailUrl = state.thumbnailUrl.trim(),
            updatedAt = nowIso
        )

        viewModelScope.launch {
            when (val result = repository.addItem(item)) {
                is SaveItemResult.Saved -> {
                    _uiState.update { it.copy(savedSuccess = true, errorMessage = null) }
                }
                is SaveItemResult.Duplicate -> {
                    _uiState.update {
                        it.copy(
                            duplicateExistingItem = result.existingItem,
                            errorMessage = "此網址已存在於收藏庫中，未重複建立。"
                        )
                    }
                }
                is SaveItemResult.Invalid -> {
                    _uiState.update { it.copy(errorMessage = result.reason) }
                }
            }
        }
    }

    class Factory(
        private val repository: CollectionRepository,
        private val metadataFetcher: LinkMetadataFetcher
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ShareViewModel(repository, metadataFetcher) as T
        }
    }
}
