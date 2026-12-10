# 我的收藏庫 (MyCollections)

統一整理 Facebook、Instagram、Threads 貼文收藏的 Android 原生 App（Kotlin + Jetpack Compose + Material 3，繁體中文 zh-TW，支援深色／淺色模式）。

## 核心特性

1. **離線優先 + Google 雲端硬碟可見資料夾同步**
   - 本機以 Room 資料庫離線運作，所有新增、編輯、刪除、匯入皆立即生效。
   - 登入 Google 帳號後，自動於可見資料夾 `My Drive/MyCollections/collections.json` 同步（絕不使用隱藏 `appDataFolder`，外部助理與您本人皆可直接檢視與讀寫）。
   - 同步採 `updatedAt` Last-Write-Wins 合併策略，覆寫本機前必先於本機自動備份，絕不靜默刪除任何項目。
   - 支援一鍵匯出 `My Drive/MyCollections/collections.csv`。
   - 離線時自動透過 WorkManager 排程佇列，恢復網路後自動同步。

2. **CSV / JSON 批次匯入與匯出（支援 500+ 筆舊收藏）**
   - 支援精確標題：`title,platform,authorName,authorUsername,url,savedAt,category,tags,notes`（`tags` 以 `;` 分隔，`savedAt` 為 ISO 8601）。
   - 匯入前顯示完整預覽：總筆數、新增筆數、重複略過（依 `url` 去重並保留原項目）、格式錯誤列與原因。
   - 支援同格式 CSV 匯出與完整欄位 JSON 匯出／匯入。

3. **Android 系統「分享」直接加入新收藏**
   - 註冊 `ACTION_SEND` (`text/plain`)，從 Facebook / Instagram / Threads 點擊分享即可匯入。
   - 自動展開短網址（如 `fb.watch`、`facebook.com/share/...`、`instagr.am`）並移除追蹤參數後再進行去重。
   - 自動辨識平台（`facebook.com`、`instagram.com`、`threads.net` / `threads.com`），盡力擷取 Open Graph 標題／作者／縮圖；若平台阻擋或離線仍保證可儲存並自由手動編輯。
   - 預設存入「收件匣（未分類）」，並依標題與作者關鍵字建議分類（羽球、健身、滑雪、福岡、美食、旅行、學習、思考 / Mind 及自訂分類），由使用者確認後儲存。

4. **收藏庫 UI**
   - 全文搜尋（標題、作者、備註、標籤、網址、原始珍藏）、平台篩選、分類篩選、標籤篩選、日期區間篩選、最新優先排序。
   - 清單／格狀切換、常用分類快速篩選列（全部、收件匣、羽球、健身、滑雪、福岡、美食）。
   - 詳情頁一鍵「開啟原始貼文」直接跳轉 Meta 原生 App 或瀏覽器。
   - 長按批次選取：批次移動分類、批次加標籤、批次刪除。
   - 自訂分類管理：新增、重新命名、刪除（刪除分類時自動將底下的貼文移至收件匣，絕不刪除貼文）。

## 建置與測試

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

產出的 Debug APK 位於：`app/build/outputs/apk/debug/app-debug.apk`。

## GitHub Actions 自動更新 APK

每次推送到 `main` 分支（或手動觸發 Actions）時，[`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) 會自動：
1. 執行全部單元測試（`testDebugUnitTest`）
2. 建置最新 APK（`assembleDebug`）
3. 上傳至 Workflow Artifacts 並自動更新 GitHub Release `latest` 中的 `MyCollections-latest.apk`

最新 APK 固定下載連結：
`https://github.com/vbnmzxc9513/MyCollections/releases/download/latest/MyCollections-latest.apk`

Google 雲端硬碟 OAuth 與固定簽章設定請參閱 [SETUP_GOOGLE_DRIVE.md](SETUP_GOOGLE_DRIVE.md)。
