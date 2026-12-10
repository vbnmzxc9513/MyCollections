package com.mycollections.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mycollections.app.data.model.Platform
import com.mycollections.app.ui.components.CategoryPill
import com.mycollections.app.ui.components.DateDisplayFormatter
import com.mycollections.app.ui.components.PlatformBadge
import com.mycollections.app.ui.viewmodel.ShareUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareImportScreen(
    uiState: ShareUiState,
    onUrlChange: (String) -> Unit,
    onPlatformChange: (Platform) -> Unit,
    onTitleChange: (String) -> Unit,
    onAuthorNameChange: (String) -> Unit,
    onAuthorUsernameChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onApplySuggestedCategory: () -> Unit,
    onTagsChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    onOpenExistingItem: (String) -> Unit,
    onCancel: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Outlined.Close, contentDescription = "關閉")
                    }
                },
                title = { Text("儲存至我的收藏庫") }
            )
        }
    ) { innerPadding ->
        if (uiState.isResolving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text("正在解析短網址並擷取貼文資訊...", style = MaterialTheme.typography.bodyMedium)
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Duplicate detection banner
            uiState.duplicateExistingItem?.let { existing ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "此貼文已在收藏庫中（不重複建立）",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = existing.displayTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlatformBadge(platform = existing.platform, compact = true)
                            CategoryPill(category = existing.category)
                            Text(
                                text = "儲存於 ${DateDisplayFormatter.formatSavedDate(existing.savedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onOpenExistingItem(existing.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("檢視／編輯現有項目")
                            }
                            OutlinedButton(onClick = onCancel) {
                                Text("關閉")
                            }
                        }
                    }
                }
                return@Column
            }

            if (uiState.errorMessage != null) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        text = uiState.errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (!uiState.metadataFetched && uiState.url.isNotBlank()) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "此平台未提供公開預覽資訊，仍可直接儲存網址並自由編輯標題與作者。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (uiState.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = uiState.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            OutlinedTextField(
                value = uiState.url,
                onValueChange = onUrlChange,
                label = { Text("貼文網址（已展開短網址）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Platform selector
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Platform.entries.forEach { p ->
                    FilterChip(
                        selected = uiState.platform == p,
                        onClick = { onPlatformChange(p) },
                        label = { Text(p.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = uiState.title,
                onValueChange = onTitleChange,
                label = { Text("標題（可手動修改）") },
                placeholder = { Text("輸入方便搜尋的標題") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uiState.authorName,
                    onValueChange = onAuthorNameChange,
                    label = { Text("作者名稱") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = uiState.authorUsername,
                    onValueChange = onAuthorUsernameChange,
                    label = { Text("作者帳號") },
                    prefix = { Text("@") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Category section: defaults to Inbox, with clickable keyword suggestion
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "分類（預設存入收件匣，可於儲存前確認或變更）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (uiState.suggestedCategory != null && uiState.selectedCategory != uiState.suggestedCategory) {
                    AssistChip(
                        onClick = onApplySuggestedCategory,
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text("建議分類：${uiState.suggestedCategory}（點此套用）") }
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedCategory.isBlank(),
                        onClick = { onCategorySelect("") },
                        label = { Text("收件匣（未分類）") }
                    )
                    uiState.availableCategories.forEach { cat ->
                        FilterChip(
                            selected = uiState.selectedCategory == cat,
                            onClick = { onCategorySelect(cat) },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = uiState.tagsText,
                onValueChange = onTagsChange,
                label = { Text("標籤（選填，以分號 ; 分隔）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = uiState.notes,
                onValueChange = onNotesChange,
                label = { Text("備註（選填）") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier
                        .weight(2f)
                        .height(48.dp)
                ) {
                    val dest = uiState.selectedCategory.ifBlank { "收件匣" }
                    Text("儲存至「$dest」")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
