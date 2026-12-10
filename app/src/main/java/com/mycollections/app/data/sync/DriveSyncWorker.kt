package com.mycollections.app.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mycollections.app.MyCollectionsApp

class DriveSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MyCollectionsApp ?: return Result.failure()
        if (app.syncManager.authManager.getLastSignedInAccount() == null) {
            return Result.success()
        }

        val outcome = app.syncManager.syncNow(forceDownload = false)
        return if (outcome.isSuccess) {
            Result.success()
        } else {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }
}
