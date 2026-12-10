# Google Drive 同步設定指南（支援個人使用與對外公開推廣）

本 App 使用 Google Sign-In 與 Google Drive REST API v3（`drive.file` 非敏感權限），將資料同步至每位使用者各自的可見資料夾：
`My Drive / MyCollections / collections.json`（及選用匯出 `collections.csv`）。

> **只需開發者設定一次！** 設定完成後，未來所有安裝此 App 的一般使用者皆無需任何設定，點擊「使用 Google 帳號登入」即可同步到各自的 Google 雲端硬碟，且完全不需要自架後端伺服器。

## 為什麼選用 `drive.file` 權限？
- **檔案完全可見**：會在 `My Drive/MyCollections/` 建立一般可見資料夾與 JSON/CSV（絕不使用隱藏 `appDataFolder`），使用者與外部助理皆可直接開啟與編輯。
- **適合公開推廣**：屬於 Google 的**非敏感權限（Non-Sensitive Scope）**，公開給大眾使用時**不需要付費 CASA 資安稽核**，只需免費完成基本 OAuth 驗證。
- **高隱私信任度**：App 僅能存取自己建立的收藏庫資料夾，不會要求讀取或刪除使用者的其他私人雲端檔案。

---

## 開發者一次性設定步驟（約 3 分鐘）

1. 前往 [Google Cloud Console](https://console.cloud.google.com/)，登入您的開發者帳號並建立（或沿用現有）一個專案，例如 `MyCollections`。
2. 啟用 **Google Drive API**：
   - 側邊欄 → **API 和服務** → **程式庫** → 搜尋 `Google Drive API` → 點擊 **啟用**。
3. 設定 **OAuth 同意畫面（Google Auth Platform）**：
   - 對象選擇 **外部 (External)**，填入 App 名稱 `我的收藏庫`。
   - **資料存取／範圍 (Scopes)**：加入 `https://www.googleapis.com/auth/drive.file`。
   - **測試階段**：於 **測試使用者 (Test users)** 加入您自己（`vbnmzxc9513@gmail.com`）與最多 100 位內測朋友的 Gmail。
   - **正式對外推廣時**：將發佈狀態切換為 **正式環境 (In production)**，並依畫面指示免費提交 OAuth 驗證即可對所有 Google 使用者開放。
4. 建立 **Android OAuth 2.0 用戶端 ID**：
   - 側邊欄 → **憑證** → **建立憑證** → **OAuth 用戶端 ID** → 應用程式類型選擇 **Android**。
   - **套件名稱 (Package name)**：`com.mycollections.app`
   - **SHA-1 憑證指紋**：填入目前 GitHub Actions 固定簽章的 SHA-1（亦可直接在 App 的「匯入、同步與設定」頁面一鍵複製）：
     ```text
     45:13:F0:2E:B6:1F:52:1F:6A:FD:92:6F:C8:7F:92:B3:78:B2:94:1A
     ```
5. 儲存後等待約 **1～3 分鐘** 讓 Google 同步設定，即可在手機 App 中直接登入並啟用雲端同步！

---

## 固定簽章說明（已完成設定）

本專案已在 GitHub Repository Secrets 設定 `DEBUG_KEYSTORE_BASE64`，每次 GitHub Actions 建置都會透過 `CI_DEBUG_KEYSTORE_FILE` 使用同一把固定簽章，確保：
- SHA-1 永久固定為 `45:13:F0:2E:B6:1F:52:1F:6A:FD:92:6F:C8:7F:92:B3:78:B2:94:1A`
- 手機下載新版 `MyCollections-latest.apk` 時可直接覆蓋升級，不需移除重裝

> 若未來上架 Google Play 商店，只需在 Google Cloud Console 額外新增一筆 Android OAuth 用戶端 ID，填入 Google Play Console 提供的 **Play App Signing SHA-1** 即可（同一個套件名稱可以對應多組 SHA-1，測試版與商店版可並存）。
