package com.mycollections.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.model.SavedItem
import com.mycollections.app.data.repository.SaveItemResult
import com.mycollections.app.data.share.UrlNormalizer
import com.mycollections.app.ui.components.CreateCategoryDialog
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemEditScreen(
    existingItem: SavedItem?,
    availableCategories: List<String>,
    existingTags: List<String>,
    onBack: () -> Unit,
    onCreateCategory: (String, (String) -> Unit) -> Unit,
    onSave: (SavedItem, Boolean, (SaveItemResult) -> Unit) -> Unit,
    onOpenExistingDuplicate: (String) -> Unit
) {
    val isNew = existingItem == null

    var url by remember(existingItem) { mutableStateOf(existingItem?.url.orEmpty()) }
    var platform by remember(existingItem) { mutableStateOf(existingItem?.platform ?: Platform.FACEBOOK) }
    var title by remember(existingItem) { mutableStateOf(existingItem?.title.orEmpty()) }
    var authorName by remember(existingItem) { mutableStateOf(existingItem?.authorName.orEmpty()) }
    var authorUsername by remember(existingItem) { mutableStateOf(existingItem?.authorUsername.orEmpty()) }
    var category by remember(existingItem) { mutableStateOf(existingItem?.category.orEmpty()) }
    var tagsText by remember(existingItem) { mutableStateOf(existingItem?.tags?.joinToString(";").orEmpty()) }
    var notes by remember(existingItem) { mutableStateOf(existingItem?.notes.orEmpty()) }
    var sourceCollection by remember(existingItem) { mutableStateOf(existingItem?.sourceCollection.orEmpty()) }
    var thumbnailUrl by remember(existingItem) { mutableStateOf(existingItem?.thumbnailUrl.orEmpty()) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var duplicateItem by remember { mutableStateOf<SavedItem?>(null) }
    var showCreateCatDialog by remember { mutableStateOf(false) }

    fun submit() {
        val parsedTags = tagsText
            .split(';', ',', '，')
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
            .distinct()

        val nowIso = Instant.now().toString()
        val itemToSave = SavedItem(
            id = existingItem?.id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            platform = platform,
            authorName = authorName.trim(),
            authorUsername = authorUsername.trim().removePrefix("@"),
            url = url.trim(),
            savedAt = existingItem?.savedAt ?: nowIso,
            category = category.trim(),
            tags = parsedTags,
            notes = notes.trim(),
            thumbnailUrl = thumbnailUrl.trim(),
            sourceCollection = sourceCollection.trim(),
            updatedAt = nowIso
        )

        onSave(itemToSave, isNew) { result ->
            when (result) {
                is SaveItemResult.Saved -> onBack()
                is SaveItemResult.Duplicate -> {
                    duplicateItem = result.existingItem
                    errorMessage = "此網址已存在於收藏庫中，不可重複新增。"
                }
                is SaveItemResult.Invalid -> {
                    duplicateItem = null
                    errorMessage = result.reason
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text(if (isNew) "新增收藏" else "編輯收藏") },
                actions = {
                    TextButton(onClick = { submit() }) {
                        Icon(Icons.Outlined.Check, contentDescription = null)
                        Text("儲存")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (duplicateItem != null) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "此貼文已在收藏庫中",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "現有標題：${duplicateItem!!.displayTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { onOpenExistingDuplicate(duplicateItem!!.id) }) {
                            Text("檢視現有項目")
                        }
                    }
                }
            } else if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            OutlinedTextField(
                value = url,
                onValueChange = { newVal ->
                    url = newVal
                    errorMessage = null
                    duplicateItem = null
                    UrlNormalizer.detectPlatform(newVal)?.let { platform = it }
                },
                label = { Text("貼文網址（必填，用於去重）") },
                placeholder = { Text("https://www.instagram.com/p/...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Platform selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("平台", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Platform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.displayName) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("標題") },
                placeholder = { Text("輸入貼文標題或摘要") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = authorName,
                    onValueChange = { authorName = it },
                    label = { Text("作者名稱") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = authorUsername,
                    onValueChange = { authorUsername = it.removePrefix("@") },
                    label = { Text("作者帳號") },
                    prefix = { Text("@") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Category picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("分類", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { showCreateCatDialog = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Text("新增分類")
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = category.isBlank(),
                        onClick = { category = "" },
                        label = { Text("收件匣（未分類）") }
                    )
                    availableCategories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            // Tags input + quick existing tag chips
            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("標籤（以分號 ; 分隔）") },
                placeholder = { Text("例如：殺球教學;雙打;必看") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (existingTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    existingTags.take(12).forEach { tag ->
                        SuggestionChip(
                            onClick = {
                                val current = tagsText.split(';', ',', '，')
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .toMutableList()
                                if (tag !in current) {
                                    current.add(tag)
                                    tagsText = current.joinToString(";")
                                }
                            },
                            label = { Text("+#$tag") }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("備註（選填）") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = sourceCollection,
                onValueChange = { sourceCollection = it },
                label = { Text("原始 Meta 珍藏名稱（選填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = thumbnailUrl,
                onValueChange = { thumbnailUrl = it },
                label = { Text("縮圖網址（選填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { submit() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (isNew) "新增至收藏庫" else "儲存變更")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showCreateCatDialog) {
        CreateCategoryDialog(
            onDismiss = { showCreateCatDialog = false },
            onCreate = { newCat, onErr ->
                onCreateCategory(newCat) { msg -> onErr(msg) }
                category = newCat
                showCreateCatDialog = false
            }
        )
    }
}
