package com.flowermanager.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.flowermanager.FlowerManagerApp

class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FlowerManagerApp ?: return Result.failure()
        val prefs = app.container.prefsStore.current()
        if (!prefs.webDav.enabled || !prefs.webDav.autoBackup || prefs.webDav.url.isBlank()) {
            return Result.success()
        }
        return runCatching {
            app.container.backupManager.runWebDavBackup(trigger = "auto")
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
