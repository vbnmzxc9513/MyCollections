# Google Drive 同步設定指南

本 App 使用 Google Sign-In 與 Google Drive REST API v3，將資料同步至您的個人可見資料夾：
`My Drive / MyCollections / collections.json`（及選用匯出 `collections.csv`）。

> 本 App 不需要自架後端伺服器，只需於 Google Cloud Console 建立一個免費的 **Android OAuth 2.0 用戶端 ID** 即可讓您的 Samsung S25 Ultra 登入 Google 帳號並存取雲端硬碟。

## 設定步驟（約 3 分鐘）

1. 前往 [Google Cloud Console](https://console.cloud.google.com/)，使用 `vbnmzxc9513@gmail.com` 登入並建立（或選擇）一個專案，例如 `MyCollections`。
2. 啟用 **Google Drive API**：
   - 側邊欄 → **API 和服務** → **程式庫** → 搜尋 `Google Drive API` → 點擊 **啟用**。
3. 設定 **OAuth 同意畫面**：
   - 側邊欄 → **Google Auth Platform / OAuth 同意畫面**。
   - 選擇 **外部 (External)**，填入 App 名稱 `我的收藏庫`。
   - **測試使用者 (Test users)**：加入 `vbnmzxc9513@gmail.com`（個人使用維持 Testing 狀態即可，無需送審）。
   - **範圍 (Scopes)**：加入 `https://www.googleapis.com/auth/drive`。
4. 建立 **Android OAuth 2.0 用戶端 ID**：
   - 側邊欄 → **憑證** → **建立憑證** → **OAuth 用戶端 ID** → 應用程式類型選擇 **Android**。
   - **套件名稱 (Package name)**：`com.mycollections.app`
   - **SHA-1 憑證指紋**：透過以下指令取得您的 Debug / Release keystore 的 SHA-1：
     ```bash
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android | grep SHA1
     ```
5. 完成後無需在 App 內寫死任何密鑰或 `google-services.json`，直接使用該 keystore 簽署的 APK 安裝於手機上，打開 App → **匯入與同步** → **使用 Google 帳號登入並啟用同步** 即可！

## 讓 GitHub Actions 每次建置保持相同簽章（建議）

GitHub Actions 預設每次執行都會產生新的隨機 `debug.keystore`，會導致：
- 每次下載最新 APK 的 SHA-1 不同（Google Drive 登入需要固定 SHA-1）
- 手機無法直接覆蓋安裝升級

只要將您的一份固定 `debug.keystore` 存成 GitHub Repository Secret 即可解決：

1. 在電腦產生（或使用現有的）`debug.keystore`，查看其 SHA-1 並填入 Google Cloud Console：
   ```bash
   keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
   keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android -keypass android | grep SHA1
   ```
2. 轉成 Base64：
   ```bash
   base64 -w 0 debug.keystore   # Linux
   # macOS 請用: base64 -i debug.keystore | tr -d '\n'
   ```
3. 到 GitHub Repo → **Settings** → **Secrets and variables** → **Actions** → **New repository secret**：
   - Name: `DEBUG_KEYSTORE_BASE64`
   - Secret: 貼上 Base64 字串

之後每次 GitHub Actions 更新 `MyCollections-latest.apk` 都會自動使用這把固定的 keystore 簽署，SHA-1 永不變動，手機可直接下載覆蓋升級！
