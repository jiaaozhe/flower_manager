package com.flowermanager.data

import android.graphics.Bitmap
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.flowermanager.data.backup.BackupArchive
import com.flowermanager.data.backup.BackupManager
import com.flowermanager.data.backup.BackupManifest
import com.flowermanager.data.backup.ManifestCounts
import com.flowermanager.data.db.GardenDatabase
import com.flowermanager.data.media.MediaStoreManager
import com.flowermanager.data.prefs.AppPrefsStore
import com.flowermanager.data.prefs.WebDavConfig
import com.flowermanager.data.repository.DraftPhotoItem
import com.flowermanager.data.repository.GardenRepository
import com.flowermanager.domain.GardenConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class GardenRepositoryAndBackupTest {

    private data class TestEnv(
        val root: File,
        val repo: GardenRepository,
        val prefs: AppPrefsStore,
        val manager: BackupManager,
    )

    private fun createTempEnv(): TestEnv {
        val root = Files.createTempDirectory("flower-test-").toFile()
        val db = GardenDatabase(File(root, "flower_manager.db"))
        val media = MediaStoreManager(root)
        val repo = GardenRepository(db, media)
        val ds = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { File(root, "prefs.preferences_pb") },
        )
        val prefs = AppPrefsStore(ds)
        val manager = BackupManager(
            rootDir = root,
            database = db,
            mediaStore = media,
            prefsStore = prefs,
            onDatabaseRestored = { repo.refresh() },
        )
        return TestEnv(root, repo, prefs, manager)
    }

    private fun startMockWebDav(stored: ConcurrentHashMap<String, ByteArray>): MockWebServer {
        return MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path ?: "/"
                    return when (request.method) {
                        "MKCOL" -> MockResponse().setResponseCode(201)
                        "PUT" -> {
                            stored[path] = request.body.readByteArray()
                            MockResponse().setResponseCode(201)
                        }
                        "GET" -> {
                            val bytes = stored[path] ?: return MockResponse().setResponseCode(404)
                            MockResponse().setResponseCode(200).setBody(Buffer().write(bytes))
                        }
                        "DELETE" -> {
                            stored.remove(path)
                            MockResponse().setResponseCode(204)
                        }
                        "PROPFIND" -> {
                            val itemsXml = stored.entries.joinToString("") { (p, bytes) ->
                                "<d:response><d:href>$p</d:href><d:propstat><d:prop>" +
                                    "<d:resourcetype/><d:getcontentlength>${bytes.size}</d:getcontentlength>" +
                                    "<d:getlastmodified>Mon, 28 Dec 2026 13:49:55 GMT</d:getlastmodified>" +
                                    "</d:prop></d:propstat></d:response>"
                            }
                            val xml = """<?xml version="1.0" encoding="utf-8"?><d:multistatus xmlns:d="DAV:">$itemsXml</d:multistatus>"""
                            MockResponse().setResponseCode(207).setBody(xml)
                        }
                        else -> MockResponse().setResponseCode(405)
                    }
                }
            }
            start()
        }
    }

    private fun createSampleJpeg(dir: File, name: String): File {
        val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        val file = File(dir, name)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        return file
    }

    @Test
    fun repositoryCrudCascadeAndBatchCareWorkAtomically() = runBlocking {
        val env = createTempEnv()
        try {
            val sampleImg = createSampleJpeg(env.root, "sample.jpg")
            val draft = DraftPhotoItem(id = "d1", file = sampleImg, stage = "盛开")

            val p1 = env.repo.createPlant(
                name = "祥云",
                species = "蝴蝶兰",
                purchaseDate = "2026-12-01",
                source = "花市",
                initialState = "成株",
                location = "客厅",
                notes = "喜散射光",
                draftPhotos = listOf(draft),
            )
            val p2 = env.repo.createPlant(
                name = "果汁阳台",
                species = "月季",
                purchaseDate = "2026-12-10",
                source = "网购",
                initialState = "小苗",
                location = "阳台",
                notes = "",
            )

            assertEquals(2, env.repo.snapshot.value.plants.size)
            val p1Photos = env.repo.snapshot.value.photosFor(p1.id)
            assertEquals(1, p1Photos.size)
            val savedPhotoFile = env.repo.mediaStore.resolveImageFile(p1Photos.first().filePath)
            assertNotNull(savedPhotoFile)
            assertTrue(savedPhotoFile!!.exists())

            env.repo.setCoverPhoto(p1.id, p1Photos.first().id)
            assertEquals(p1Photos.first().id, env.repo.snapshot.value.plantById(p1.id)?.coverPhotoId)
            env.repo.deletePhoto(p1Photos.first().id)
            assertNull(env.repo.snapshot.value.plantById(p1.id)?.coverPhotoId)
            assertFalse(savedPhotoFile.exists())

            val careDay = LocalDate.of(2026, 12, 20)
            env.repo.logCare(listOf(p1.id, p2.id), GardenConstants.CARE_WATER, date = careDay)
            env.repo.logCare(
                listOf(p1.id),
                GardenConstants.CARE_FERTILIZE,
                date = careDay,
                fertilizerTypes = listOf("开花肥", "螯合铁", "开花肥"),
            )
            env.repo.logCare(
                listOf(p2.id),
                GardenConstants.CARE_FERTILIZE,
                date = careDay,
                fertilizerTypes = listOf("通用开花肥"),
            )
            assertEquals("2026-12-27T00:00:00", env.repo.snapshot.value.plantById(p1.id)?.nextWaterDate)
            assertEquals("2027-01-19T00:00:00", env.repo.snapshot.value.plantById(p1.id)?.nextFertilizeDate)
            assertEquals("2026-12-27T00:00:00", env.repo.snapshot.value.plantById(p2.id)?.nextWaterDate)
            val p1FertLog = env.repo.snapshot.value.lastCareLog(p1.id, GardenConstants.CARE_FERTILIZE)
            assertEquals(listOf("开花肥", "螯合铁"), p1FertLog?.fertilizerTypes)
            assertEquals("开花肥 + 螯合铁", p1FertLog?.fertilizerSummary)

            val fertImg1 = createSampleJpeg(env.root, "fert1.jpg")
            val fertImg2 = createSampleJpeg(env.root, "fert2.jpg")
            val fert = env.repo.addFertilizer(
                name = "开花肥",
                tags = listOf("促花", "高磷钾", "促花"),
                dilutionRatio = "1:1000",
                notes = "花期每周一次",
                draftPhoto = DraftPhotoItem(id = "fd1", file = fertImg1),
            )
            assertEquals(1, env.repo.snapshot.value.fertilizers.size)
            assertEquals(listOf("促花", "高磷钾"), fert.tags)
            assertEquals("1:1000", fert.dilutionRatio)
            assertEquals("花期每周一次", fert.notes)
            val oldFertImgFile = env.repo.mediaStore.resolveImageFile(fert.photoPath)
            assertTrue(oldFertImgFile != null && oldFertImgFile.exists())

            val renamed = env.repo.updateFertilizer(
                id = fert.id,
                name = "花多多2号",
                tags = listOf("促花", "叶面肥"),
                dilutionRatio = "1:1500",
                notes = "避开正午",
                draftPhoto = DraftPhotoItem(id = "fd2", file = fertImg2),
            )
            assertEquals("花多多2号", renamed.name)
            assertEquals(listOf("促花", "叶面肥"), renamed.tags)
            assertEquals("1:1500", renamed.dilutionRatio)
            assertEquals("避开正午", renamed.notes)
            assertFalse("Replaced fertilizer photo must be cleaned up", oldFertImgFile!!.exists())
            val newFertImgFile = env.repo.mediaStore.resolveImageFile(renamed.photoPath)
            assertTrue(newFertImgFile != null && newFertImgFile.exists())
            assertEquals(1, env.repo.snapshot.value.fertilizerUsageCounts()["花多多2号"])
            assertEquals(1, env.repo.snapshot.value.fertilizerUsageCounts()["螯合铁"])
            assertEquals(1, env.repo.snapshot.value.fertilizerUsageCounts()["通用开花肥"])
            assertNull(env.repo.snapshot.value.fertilizerUsageCounts()["开花肥"])
            assertEquals(
                listOf("花多多2号", "螯合铁"),
                env.repo.snapshot.value.lastCareLog(p1.id, GardenConstants.CARE_FERTILIZE)?.fertilizerTypes,
            )
            assertEquals(
                listOf("通用开花肥"),
                env.repo.snapshot.value.lastCareLog(p2.id, GardenConstants.CARE_FERTILIZE)?.fertilizerTypes,
            )

            val removedPhoto = env.repo.updateFertilizer(
                id = fert.id,
                name = "花多多2号",
                tags = renamed.tags,
                dilutionRatio = renamed.dilutionRatio,
                notes = renamed.notes,
                removeExistingPhoto = true,
            )
            assertNull(removedPhoto.photoPath)
            assertFalse("Removed fertilizer photo must be deleted", newFertImgFile!!.exists())

            env.repo.deleteAllPlants()
            assertEquals(0, env.repo.snapshot.value.plants.size)
            assertEquals(0, env.repo.snapshot.value.careLogs.size)
            assertEquals(1, env.repo.snapshot.value.fertilizers.size)
        } finally {
            env.repo.database.close()
            env.root.deleteRecursively()
        }
    }

    @Test
    fun webDavBackupAndRestorePreservesAllDataAndRejectsCorruptArchives() = runBlocking {
        val envA = createTempEnv()
        val envB = createTempEnv()
        val stored = ConcurrentHashMap<String, ByteArray>()
        val server = startMockWebDav(stored)
        try {
            val davCfg = WebDavConfig(
                enabled = true,
                url = server.url("/dav/").toString(),
                username = "u",
                password = "p",
                remoteDir = "flower-manager-backups",
            )
            envA.prefs.saveWebDavConfig(davCfg)
            envB.prefs.saveWebDavConfig(davCfg)

            val img = createSampleJpeg(envA.root, "orchid.jpg")
            val plant = envA.repo.createPlant(
                name = "星月",
                species = "蝴蝶兰",
                purchaseDate = "2026-12-05",
                source = "花市",
                initialState = "成株",
                location = "窗台",
                notes = "花剑健壮",
                draftPhotos = listOf(DraftPhotoItem(id = "d1", file = img, stage = "花苞")),
            )
            envA.repo.logCare(listOf(plant.id), GardenConstants.CARE_WATER, LocalDate.of(2026, 12, 25))
            envA.repo.logCare(
                listOf(plant.id),
                GardenConstants.CARE_FERTILIZE,
                LocalDate.of(2026, 12, 26),
                fertilizerTypes = listOf("通用型复合肥", "螯合铁"),
            )
            envA.repo.addFertilizer(
                name = "通用型复合肥",
                tags = listOf("通用", "缓释"),
                dilutionRatio = "1:1000",
                notes = "生长期使用",
            )
            envA.repo.savePhotoStages(listOf("刚买", "复花"))

            val runRes = envA.manager.runWebDavBackup("manual")
            assertEquals(1, runRes.manifest.counts.plants)
            assertEquals(2, runRes.manifest.counts.careLogs)
            assertEquals(1, runRes.manifest.counts.photos)
            assertEquals(1, runRes.manifest.counts.fertilizers)
            assertEquals(1, runRes.manifest.counts.imageFiles)

            // Restore into clean environment B over WebDAV
            val restored = envB.manager.restoreFromWebDav(runRes.backup.name)
            assertEquals(1, restored.manifest.counts.plants)
            assertEquals(1, envB.repo.snapshot.value.plants.size)
            assertEquals("星月", envB.repo.snapshot.value.plants.first().name)
            val restoredFert = envB.repo.snapshot.value.fertilizers.first()
            assertEquals("通用型复合肥", restoredFert.name)
            assertEquals(listOf("通用", "缓释"), restoredFert.tags)
            assertEquals("1:1000", restoredFert.dilutionRatio)
            assertEquals("生长期使用", restoredFert.notes)
            val restoredFertLog = envB.repo.snapshot.value.careLogs.first { it.isFertilize }
            assertEquals(listOf("通用型复合肥", "螯合铁"), restoredFertLog.fertilizerTypes)
            assertEquals(listOf("刚买", "复花"), envB.repo.snapshot.value.settings.photoStages)
            val restoredImg = envB.repo.mediaStore.resolveImageFile(envB.repo.snapshot.value.photos.first().filePath)
            assertTrue(restoredImg != null && restoredImg.exists())

            // Corrupt remote ZIP must be rejected without touching existing data
            val badName = "flower-manager-20261228-000001.zip"
            val badZip = File(envB.root, badName)
            ZipOutputStream(FileOutputStream(badZip)).use { zos ->
                val fakeManifest = Json.encodeToString(
                    BackupManifest(
                        version = 1,
                        app = "flower-manager",
                        createdAt = "2026-12-28T00:00:00Z",
                        dbSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
                        counts = ManifestCounts(),
                    ),
                )
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(fakeManifest.toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("flower_manager.db"))
                zos.write("not-a-db".toByteArray())
                zos.closeEntry()
            }
            stored["/dav/flower-manager-backups/$badName"] = badZip.readBytes()

            var threw = false
            try {
                envB.manager.restoreFromWebDav(badName)
            } catch (_: Exception) {
                threw = true
            }
            assertTrue("Corrupt archive must fail validation", threw)
            assertEquals(1, envB.repo.snapshot.value.plants.size)
        } finally {
            server.shutdown()
            envA.repo.database.close()
            envB.repo.database.close()
            envA.root.deleteRecursively()
            envB.root.deleteRecursively()
        }
    }

    @Test
    fun saveWebDavConfigTrimsWhitespaceAroundCredentials() = runBlocking {
        val env = createTempEnv()
        try {
            env.prefs.saveWebDavConfig(
                WebDavConfig(
                    enabled = true,
                    url = "  https://dav.jianguoyun.com/dav/ \n",
                    username = " user@example.com ",
                    password = " secret-app-token \n",
                    remoteDir = " flower-manager-backups ",
                ),
            )
            val saved = env.prefs.current().webDav
            assertEquals("https://dav.jianguoyun.com/dav/", saved.url)
            assertEquals("user@example.com", saved.username)
            assertEquals("secret-app-token", saved.password)
            assertEquals("flower-manager-backups", saved.remoteDir)
        } finally {
            env.repo.database.close()
            env.root.deleteRecursively()
        }
    }

    @Test
    fun legacyFertilizersTableWithoutMetadataColumnsUpgradesCleanly() = runBlocking {
        val root = Files.createTempDirectory("flower-legacy-fert-").toFile()
        val dbFile = File(root, "flower_manager.db")
        try {
            val raw = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            raw.execSQL(
                """
                CREATE TABLE plants (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    coverPhotoId INTEGER
                )
                """.trimIndent(),
            )
            raw.execSQL(
                """
                CREATE TABLE fertilizers (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    photoPath TEXT,
                    createdAt TEXT
                )
                """.trimIndent(),
            )
            raw.execSQL(
                "INSERT INTO fertilizers (name, photoPath, createdAt) VALUES ('花多多1号', NULL, '2026-12-01T00:00:00Z')",
            )
            raw.execSQL(
                """
                CREATE TABLE care_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    plantId INTEGER NOT NULL,
                    type TEXT NOT NULL,
                    date TEXT NOT NULL,
                    notes TEXT,
                    fertilizerType TEXT,
                    createdAt TEXT
                )
                """.trimIndent(),
            )
            raw.execSQL(
                "INSERT INTO care_logs (plantId, type, date, notes, fertilizerType, createdAt) " +
                    "VALUES (1, 'fertilize', '2026-12-10', '', '花多多1号', '2026-12-10T00:00:00Z')",
            )
            raw.close()

            val db = GardenDatabase(dbFile)
            try {
                val list = db.listFertilizers()
                assertEquals(1, list.size)
                assertEquals("花多多1号", list.first().name)
                assertEquals(emptyList<String>(), list.first().tags)
                assertEquals("", list.first().dilutionRatio)
                assertEquals("", list.first().notes)
                assertEquals(listOf("花多多1号"), db.listCareLogs().first().fertilizerTypes)

                val updated = db.updateFertilizer(
                    id = list.first().id,
                    name = "花多多1号通用",
                    photoPath = null,
                    tags = listOf("通用", "促叶"),
                    dilutionRatio = "1:1000",
                    notes = "均衡肥",
                )
                assertNotNull(updated)
                assertEquals(listOf("通用", "促叶"), updated!!.tags)
                assertEquals("1:1000", updated.dilutionRatio)
                assertEquals("均衡肥", updated.notes)
                assertEquals(listOf("花多多1号通用"), db.listCareLogs().first().fertilizerTypes)
            } finally {
                db.close()
            }
        } finally {
            root.deleteRecursively()
        }
    }
}
