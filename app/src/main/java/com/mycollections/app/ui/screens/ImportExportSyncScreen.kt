package com.mycollections.app.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mycollections.app.data.io.CsvCodec
import com.mycollections.app.data.local.BackupEntry
import com.mycollections.app.data.model.SyncStatus
import com.mycollections.app.data.model.ThemeMode
import com.mycollections.app.ui.components.DateDisplayFormatter
import com.mycollections.app.ui.components.SyncStatusPill
import com.mycollections.app.ui.viewmodel.ImportExportViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportExportSyncScreen(
    viewModel: ImportExportViewModel,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val pendingConsent by viewModel.pendingConsentIntent.collectAsStateWithLifecycle()

    var pendingRestoreEntry by remember { mutableStateOf<BackupEntry?>(null) }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.handleGoogleSignInResult(result.data)
    }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.syncManager.clearPendingConsentIntent()
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.syncNow()
        }
    }

    LaunchedEffect(pendingConsent) {
        pendingConsent?.let { intent ->
            consentLauncher.launch(intent)
        }
    }

    // CSV file picker
    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = readTextFromUri(context, uri)
                val name = queryFileName(context, uri) ?: "匯入的 CSV"
                if (content != null) {
                    viewModel.previewCsv(content, name)
                } else {
                    Toast.makeText(context, "無法讀取所選檔案", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // JSON file picker
    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = readTextFromUri(context, uri)
                val name = queryFileName(context, uri) ?: "匯入的 JSON"
                if (content != null) {
                    viewModel.previewJson(content, name)
                } else {
                    Toast.makeText(context, "無法讀取所選檔案", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Export CSV document creator
    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.generateCsvExport()
                val ok = writeTextToUri(context, uri, csv)
                Toast.makeText(
                    context,
                    if (ok) "已匯出 collections.csv" else "匯出 CSV 失敗",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Export JSON document creator
    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.generateJsonExport()
                val ok = writeTextToUri(context, uri, json)
                Toast.makeText(
                    context,
                    if (ok) "已匯出 collections.json" else "匯出 JSON 失敗",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("匯入、同步與設定", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.isBusy) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(uiState.busyMessage, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            uiState.statusBanner?.let { banner ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearStatusBanner() }) {
                            Text("關閉")
                        }
                    }
                }
            }

            // 1. Google Drive Sync Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Google 雲端硬碟同步", style = MaterialTheme.typography.titleMedium)
                        SyncStatusPill(syncState = syncState, onClick = { viewModel.syncNow() })
                    }

                    Text(
                        text = "同步路徑：My Drive / MyCollections / collections.json（可見資料夾，非隱藏 appDataFolder）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (syncState.accountEmail != null) {
                        Text(
                            text = "已登入帳號：${syncState.accountEmail}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "上次同步時間：${DateDisplayFormatter.formatDateTime(syncState.lastSyncAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        syncState.message?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.syncNow() },
                                enabled = syncState.status != SyncStatus.SYNCING,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("立即同步")
                            }
                            OutlinedButton(
                                onClick = { viewModel.exportCsvToGoogleDrive() },
                                enabled = !uiState.isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("匯出 CSV 至雲端")
                            }
                        }

                        TextButton(
                            onClick = { viewModel.signOutGoogle() },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("登出 Google 帳號")
                        }
                    } else {
                        Text(
                            text = "登入您的 Google 帳號即可於 My Drive/MyCollections 自動同步收藏庫。離線時所有功能皆可正常使用並自動排程同步。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                googleSignInLauncher.launch(viewModel.syncManager.authManager.getSignInIntent())
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("使用 Google 帳號登入並啟用同步")
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp)

                    val appSha1 = remember(context) { getAppSigningSha1(context) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "OAuth 設定資訊（套件：${context.packageName}）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "SHA-1: $appSha1",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("App SHA-1", appSha1))
                                Toast.makeText(context, "已複製 SHA-1", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(
                                Icons.Outlined.ContentCopy,
                                contentDescription = "複製 SHA-1",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // 2. CSV & JSON Import / Export Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("CSV / JSON 匯入與匯出", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "匯入前將顯示預覽（總筆數、新增、重複略過、錯誤），自動依 url 去重，支援一次匯入 500 筆以上舊收藏。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "CSV 標題格式：\n${CsvCodec.HEADER_LINE}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { csvPickerLauncher.launch(arrayOf("text/*", "text/csv", "application/csv", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("匯入 CSV")
                        }
                        OutlinedButton(
                            onClick = { csvExportLauncher.launch("collections.csv") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("匯出 CSV")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { jsonPickerLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("匯入 JSON")
                        }
                        OutlinedButton(
                            onClick = { jsonExportLauncher.launch("collections.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("匯出 JSON")
                        }
                    }
                }
            }

            // 3. Local Backups Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("本機安全備份", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "每次從雲端寫入本機前皆會自動保存一份本機備份，確保資料永不遺失。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uiState.backups.isEmpty()) {
                        Text(
                            text = "目前尚無自動備份紀錄。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    } else {
                        uiState.backups.take(5).forEachIndexed { idx, entry ->
                            if (idx > 0) HorizontalDivider(thickness = 0.5.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.createdAtLabel, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${entry.fileName} (${entry.sizeBytes / 1024} KB)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { pendingRestoreEntry = entry }) {
                                    Text("還原")
                                }
                            }
                        }
                    }
                }
            }

            // 4. Appearance / Theme Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("外觀主題", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Import Preview Dialog
    uiState.activePreview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            onDismiss = { viewModel.dismissPreview() },
            onConfirmImport = { viewModel.confirmImport() }
        )
    }

    // Import Result Dialog
    uiState.lastImportReport?.let { report ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissImportReport() },
            title = { Text("匯入完成") },
            text = {
                Text(
                    "已成功新增 ${report.importedCount} 筆收藏。\n" +
                        "略過重複網址：${report.skippedDuplicateCount} 筆（保留原項目）\n" +
                        "格式錯誤略過：${report.errorCount} 筆"
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissImportReport() }) { Text("好") }
            }
        )
    }

    // Restore backup confirmation
    pendingRestoreEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingRestoreEntry = null },
            title = { Text("還原本機備份？") },
            text = {
                Text("將從 ${entry.createdAtLabel} 的備份還原收藏資料。還原前會先備份您目前的資料。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.restoreBackup(entry)
                        pendingRestoreEntry = null
                    }
                ) { Text("確定還原") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreEntry = null }) { Text("取消") }
            }
        )
    }
}

private suspend fun readTextFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
    }.getOrNull()
}

private suspend fun writeTextToUri(context: Context, uri: Uri, content: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(content) }
        true
    }.getOrDefault(false)
}

private fun queryFileName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}

@Suppress("DEPRECATION")
private fun getAppSigningSha1(context: Context): String {
    return runCatching {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
            info.signingInfo?.apkContentsSigners
        } else {
            val info = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNATURES
            )
            info.signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching "無法讀取"
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { b -> "%02X".format(b) }
    }.getOrDefault("無法讀取")
}

