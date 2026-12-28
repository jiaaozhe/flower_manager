package com.flowermanager.data.backup

import com.flowermanager.data.db.GardenDatabase
import com.flowermanager.data.media.MediaStoreManager
import com.flowermanager.data.prefs.AppPrefsStore
import com.flowermanager.data.prefs.BackupStatus
import com.flowermanager.data.prefs.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class BackupRunResult(
    val backup: RemoteBackup,
    val manifest: BackupManifest,
    val prunedCount: Int,
    val status: BackupStatus,
)

data class RestoreRunResult(
    val sourceName: String,
    val manifest: BackupManifest,
)

class BackupBusyException : IOException("已有备份或恢复任务正在进行中，请稍后再试")

class BackupManager(
    private val rootDir: File,
    private val database: GardenDatabase,
    private val mediaStore: MediaStoreManager,
    private val prefsStore: AppPrefsStore,
    private val onDatabaseRestored: suspend () -> Unit,
    private val httpClient: OkHttpClient = WebDavClient.defaultHttpClient(),
) {
    private val opMutex = Mutex()

    suspend fun testConnection(configOverride: WebDavConfig? = null) = withContext(Dispatchers.IO) {
        val cfg = configOverride ?: prefsStore.current().webDav
        val client = buildClient(cfg)
        client.testConnection()
    }

    suspend fun listRemoteBackups(): List<RemoteBackup> = withContext(Dispatchers.IO) {
        val cfg = prefsStore.current().webDav
        buildClient(cfg).listBackups()
    }

    suspend fun deleteRemoteBackup(filename: String) = withContext(Dispatchers.IO) {
        val cfg = prefsStore.current().webDav
        buildClient(cfg).deleteFile(filename)
    }

    suspend fun runWebDavBackup(trigger: String = "manual"): BackupRunResult = withContext(Dispatchers.IO) {
        if (!opMutex.tryLock()) throw BackupBusyException()
        try {
            val cfg = prefsStore.current().webDav
            val client = buildClient(cfg)

            val now = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS)
            val filename = "flower-manager-${now.format(FILENAME_TIME_FMT)}.zip"
            val workDir = createWorkDir("pack")
            try {
                val zipFile = File(workDir, filename)
                val built = BackupArchive.buildArchive(
                    database = database,
                    imagesDir = mediaStore.imagesDir,
                    workDir = workDir,
                    destZipFile = zipFile,
                )
                client.uploadFile(filename, zipFile)

                var pruned = 0
                if (cfg.keepCount > 0) {
                    runCatching {
                        val list = client.listBackups()
                        if (list.size > cfg.keepCount) {
                            for (old in list.drop(cfg.keepCount)) {
                                runCatching {
                                    client.deleteFile(old.name)
                                    pruned++
                                }
                            }
                        }
                    }
                }

                val status = BackupStatus(
                    lastBackupAt = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                    lastBackupFile = filename,
                    lastBackupSize = built.sizeBytes,
                    lastStatus = "success",
                    lastError = "",
                    lastTrigger = trigger,
                )
                prefsStore.saveBackupStatus(status)

                BackupRunResult(
                    backup = RemoteBackup(
                        name = filename,
                        size = built.sizeBytes,
                        modifiedAt = now.withOffsetSameInstant(ZoneOffset.UTC)
                            .format(DateTimeFormatter.ISO_INSTANT),
                    ),
                    manifest = built.manifest,
                    prunedCount = pruned,
                    status = status,
                )
            } catch (t: Throwable) {
                val prev = prefsStore.current().backupStatus
                prefsStore.saveBackupStatus(
                    prev.copy(
                        lastStatus = "error",
                        lastError = t.message ?: "备份失败",
                        lastTrigger = trigger,
                    ),
                )
                throw t
            } finally {
                workDir.deleteRecursively()
            }
        } finally {
            opMutex.unlock()
        }
    }

    suspend fun restoreFromWebDav(filename: String): RestoreRunResult = withContext(Dispatchers.IO) {
        if (!WebDavClient.isValidBackupFilename(filename)) {
            throw WebDavException("无效的备份文件名")
        }
        if (!opMutex.tryLock()) throw BackupBusyException()
        try {
            val cfg = prefsStore.current().webDav
            val client = buildClient(cfg)
            val workDir = createWorkDir("restore")
            try {
                val zipFile = File(workDir, filename)
                client.downloadFile(filename, zipFile)
                val manifest = restoreValidatedZipLocked(zipFile, workDir)
                RestoreRunResult(sourceName = filename, manifest = manifest)
            } finally {
                workDir.deleteRecursively()
            }
        } finally {
            opMutex.unlock()
        }
    }

    private suspend fun restoreValidatedZipLocked(zipFile: File, workDir: File): BackupManifest {
        val stagingDir = File(workDir, "staged")
        val staged = BackupArchive.extractAndValidateArchive(zipFile, stagingDir)

        database.replace {
            val prevDb = File(workDir, "prev.db")
            val prevImages = File(workDir, "prev-images")
            var hadPrevDb = false
            var hadPrevImages = false

            fun rollback() {
                if (hadPrevDb) {
                    database.dbFile.delete()
                    moveReplacing(prevDb, database.dbFile)
                }
                if (hadPrevImages) {
                    mediaStore.imagesDir.deleteRecursively()
                    moveReplacing(prevImages, mediaStore.imagesDir)
                }
            }

            File(database.dbFile.path + "-wal").delete()
            File(database.dbFile.path + "-shm").delete()
            File(database.dbFile.path + "-journal").delete()

            if (database.dbFile.exists()) {
                moveReplacing(database.dbFile, prevDb)
                hadPrevDb = true
            }
            if (mediaStore.imagesDir.exists()) {
                try {
                    moveReplacing(mediaStore.imagesDir, prevImages)
                    hadPrevImages = true
                } catch (t: Throwable) {
                    rollback()
                    throw t
                }
            }

            try {
                moveReplacing(staged.dbFile, database.dbFile)
                moveReplacing(staged.imagesDir, mediaStore.imagesDir)
            } catch (t: Throwable) {
                rollback()
                throw IOException("替换本地数据失败，已自动回滚: ${t.message}", t)
            }
        }

        onDatabaseRestored()
        return staged.manifest
    }

    private fun buildClient(cfg: WebDavConfig): WebDavClient {
        if (cfg.url.isBlank()) {
            throw WebDavException("请先配置 WebDAV 服务器地址并保存")
        }
        return WebDavClient(
            rawUrl = cfg.url,
            remoteDir = cfg.remoteDir,
            username = cfg.username,
            password = cfg.password,
            httpClient = httpClient,
        )
    }

    private fun createWorkDir(prefix: String): File {
        val tmpRoot = File(rootDir, ".backup-tmp").apply { mkdirs() }
        return File(tmpRoot, "${prefix}-${System.currentTimeMillis()}-${System.nanoTime() and 0xFFFF}")
            .apply { mkdirs() }
    }

    companion object {
        private val FILENAME_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

        private fun moveReplacing(src: File, dst: File) {
            if (dst.exists()) {
                if (dst.isDirectory) dst.deleteRecursively() else dst.delete()
            }
            if (src.renameTo(dst)) return
            if (src.isDirectory) {
                src.copyRecursively(dst, overwrite = true)
                src.deleteRecursively()
            } else {
                src.copyTo(dst, overwrite = true)
                src.delete()
            }
        }
    }
}
