package com.mycollections.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mycollections.app.data.io.ImportPreview
import com.mycollections.app.data.io.ImportRowStatus
import com.mycollections.app.ui.theme.SyncErrorRed
import com.mycollections.app.ui.theme.SyncSuccessGreen
import com.mycollections.app.ui.theme.SyncWarningAmber

@Composable
fun ImportPreviewDialog(
    preview: ImportPreview,
    onDismiss: () -> Unit,
    onConfirmImport: () -> Unit
) {
    var statusFilter by remember { mutableStateOf<ImportRowStatus?>(null) }

    val displayedRows = remember(preview.rows, statusFilter) {
        if (statusFilter == null) preview.rows else preview.rows.filter { it.status == statusFilter }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .padding(vertical = 16.dp),
        title = {
            Column {
                Text("匯入預覽", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = preview.sourceLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (preview.fatalError != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = preview.fatalError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    // Summary metric cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryStatCard("總筆數", preview.totalRows, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        SummaryStatCard("新增", preview.newItems.size, SyncSuccessGreen, Modifier.weight(1f))
                        SummaryStatCard("重複略過", preview.duplicateCount, SyncWarningAmber, Modifier.weight(1f))
                        SummaryStatCard("錯誤", preview.errorCount, SyncErrorRed, Modifier.weight(1f))
                    }

                    // Filter tabs inside preview
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("全部") }
                        )
                        FilterChip(
                            selected = statusFilter == ImportRowStatus.NEW,
                            onClick = { statusFilter = ImportRowStatus.NEW },
                            label = { Text("新增") }
                        )
                        FilterChip(
                            selected = statusFilter == ImportRowStatus.DUPLICATE,
                            onClick = { statusFilter = ImportRowStatus.DUPLICATE },
                            label = { Text("重複") }
                        )
                        FilterChip(
                            selected = statusFilter == ImportRowStatus.ERROR,
                            onClick = { statusFilter = ImportRowStatus.ERROR },
                            label = { Text("錯誤") }
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(displayedRows, key = { "${it.rowNumber}_${it.rawUrl}_${it.status}" }) { row ->
                            val (badgeText, badgeColor) = when (row.status) {
                                ImportRowStatus.NEW -> "新增" to SyncSuccessGreen
                                ImportRowStatus.DUPLICATE -> "重複" to SyncWarningAmber
                                ImportRowStatus.ERROR -> "錯誤" to SyncErrorRed
                            }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(badgeColor.copy(alpha = 0.15f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = badgeText,
                                            color = badgeColor,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    Text(
                                        text = "第 ${row.rowNumber} 列",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (row.item != null) {
                                        Text(
                                            text = row.item.platform.shortLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = row.rawTitle.ifBlank { row.rawUrl.ifBlank { "(空白)" } },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = row.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (row.status == ImportRowStatus.ERROR) {
                                        SyncErrorRed
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                HorizontalDivider(thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (preview.fatalError == null) {
                Button(
                    onClick = onConfirmImport,
                    enabled = preview.newItems.isNotEmpty()
                ) {
                    Text("確認匯入 ${preview.newItems.size} 筆")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = color,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
