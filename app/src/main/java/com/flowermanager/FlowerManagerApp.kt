package com.flowermanager

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.request.crossfade
import com.flowermanager.data.backup.BackupManager
import com.flowermanager.data.db.GardenDatabase
import com.flowermanager.data.matting.U2NetMattingEngine
import com.flowermanager.data.media.MediaStoreManager
import com.flowermanager.data.prefs.AppPrefsStore
import com.flowermanager.data.repository.GardenRepository
import com.flowermanager.data.update.AppUpdateManager
import com.flowermanager.worker.CareReminderWorker
import com.flowermanager.worker.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class AppContainer(app: Application) {
    val rootDir: File = app.filesDir
    val database: GardenDatabase = GardenDatabase(File(rootDir, "flower_manager.db"))
    val mediaStore: MediaStoreManager = MediaStoreManager(rootDir)
    val prefsStore: AppPrefsStore = AppPrefsStore(app)
    val repository: GardenRepository = GardenRepository(
        database = database,
        mediaStore = mediaStore,
        loadEagerly = false,
    )
    val mattingEngine: U2NetMattingEngine = U2NetMattingEngine(app)
    val workScheduler: WorkScheduler = WorkScheduler(app)
    val backupManager: BackupManager = BackupManager(
        rootDir = rootDir,
        database = database,
        mediaStore = mediaStore,
        prefsStore = prefsStore,
        onDatabaseRestored = { repository.refresh() },
    )
    val updateManager: AppUpdateManager = AppUpdateManager(app, prefsStore)
}

class FlowerManagerApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        CareReminderWorker.ensureChannel(this)
        appScope.launch {
            val prefs = container.prefsStore.current()
            container.workScheduler.syncCareReminder(prefs.reminder)
            container.workScheduler.syncAutoBackup(prefs.webDav)
            container.updateManager.cleanupStaleApks()
            container.updateManager.checkSilentlyIfDue()
        }
    }

    override fun newImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }
}
