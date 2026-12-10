package com.mycollections.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mycollections.app.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "my_collections_prefs")

class PreferencesStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_SYNC_AT = stringPreferencesKey("last_sync_at")
        val PENDING_SYNC = booleanPreferencesKey("pending_sync")
        val DRIVE_FOLDER_ID = stringPreferencesKey("drive_folder_id")
        val DRIVE_JSON_FILE_ID = stringPreferencesKey("drive_json_file_id")
        val DRIVE_MODIFIED_TIME = stringPreferencesKey("drive_modified_time")
        val ACCOUNT_EMAIL = stringPreferencesKey("account_email")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    val lastSyncAt: Flow<String?> = context.dataStore.data.map { it[Keys.LAST_SYNC_AT] }
    val pendingSync: Flow<Boolean> = context.dataStore.data.map { it[Keys.PENDING_SYNC] ?: false }
    val accountEmail: Flow<String?> = context.dataStore.data.map { it[Keys.ACCOUNT_EMAIL] }
    val driveJsonFileId: Flow<String?> = context.dataStore.data.map { it[Keys.DRIVE_JSON_FILE_ID] }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setPendingSync(pending: Boolean) {
        context.dataStore.edit { it[Keys.PENDING_SYNC] = pending }
    }

    suspend fun isPendingSync(): Boolean {
        return context.dataStore.data.first()[Keys.PENDING_SYNC] ?: false
    }

    suspend fun setAccountEmail(email: String?) {
        context.dataStore.edit { prefs ->
            if (email.isNullOrBlank()) {
                prefs.remove(Keys.ACCOUNT_EMAIL)
                prefs.remove(Keys.DRIVE_FOLDER_ID)
                prefs.remove(Keys.DRIVE_JSON_FILE_ID)
                prefs.remove(Keys.DRIVE_MODIFIED_TIME)
            } else {
                prefs[Keys.ACCOUNT_EMAIL] = email
            }
        }
    }

    suspend fun recordSyncSuccess(
        syncTimeIso: String,
        folderId: String?,
        jsonFileId: String?,
        driveModifiedTime: String?
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_AT] = syncTimeIso
            prefs[Keys.PENDING_SYNC] = false
            if (!folderId.isNullOrBlank()) prefs[Keys.DRIVE_FOLDER_ID] = folderId
            if (!jsonFileId.isNullOrBlank()) prefs[Keys.DRIVE_JSON_FILE_ID] = jsonFileId
            if (!driveModifiedTime.isNullOrBlank()) prefs[Keys.DRIVE_MODIFIED_TIME] = driveModifiedTime
        }
    }

    suspend fun getDriveFolderId(): String? = context.dataStore.data.first()[Keys.DRIVE_FOLDER_ID]
    suspend fun getDriveJsonFileId(): String? = context.dataStore.data.first()[Keys.DRIVE_JSON_FILE_ID]
    suspend fun getLastDriveModifiedTime(): String? = context.dataStore.data.first()[Keys.DRIVE_MODIFIED_TIME]
    suspend fun getLastSyncAt(): String? = context.dataStore.data.first()[Keys.LAST_SYNC_AT]
}
