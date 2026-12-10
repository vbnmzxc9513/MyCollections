package com.mycollections.app

import android.app.Application
import com.mycollections.app.data.local.AppDatabase
import com.mycollections.app.data.local.LocalBackupManager
import com.mycollections.app.data.local.PreferencesStore
import com.mycollections.app.data.repository.CollectionRepository
import com.mycollections.app.data.share.LinkMetadataFetcher
import com.mycollections.app.data.sync.GoogleAuthManager
import com.mycollections.app.data.sync.SyncManager

class MyCollectionsApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var preferencesStore: PreferencesStore
        private set

    lateinit var backupManager: LocalBackupManager
        private set

    lateinit var authManager: GoogleAuthManager
        private set

    lateinit var syncManager: SyncManager
        private set

    lateinit var repository: CollectionRepository
        private set

    lateinit var linkMetadataFetcher: LinkMetadataFetcher
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        preferencesStore = PreferencesStore(this)
        backupManager = LocalBackupManager(this)
        authManager = GoogleAuthManager(this)
        syncManager = SyncManager(
            context = this,
            database = database,
            preferencesStore = preferencesStore,
            backupManager = backupManager,
            authManager = authManager
        )
        repository = CollectionRepository(
            database = database,
            syncManager = syncManager,
            backupManager = backupManager
        )
        linkMetadataFetcher = LinkMetadataFetcher()
    }
}
