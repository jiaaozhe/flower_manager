package com.flowermanager.data

import com.flowermanager.data.update.AppUpdateManager
import com.flowermanager.data.update.ReleaseUpdateInfo
import com.flowermanager.data.update.UpdateCheckResult
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest

class AppUpdateManagerTest {
    private lateinit var server: MockWebServer
    private lateinit var updatesDir: File

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        updatesDir = Files.createTempDirectory("flower-update-test-").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        updatesDir.deleteRecursively()
    }

    @Test
    fun compareVersionHandlesTwoAndThreeSegmentSemVer() {
        assertEquals(0, AppUpdateManager.compareVersion("0.1", "0.1.0"))
        assertEquals(0, AppUpdateManager.compareVersion("v0.1.0", "0.1.0"))
        assertTrue(AppUpdateManager.compareVersion("v0.1.1", "0.1.0") > 0)
        assertTrue(AppUpdateManager.compareVersion("v0.2", "0.1.9") > 0)
        assertTrue(AppUpdateManager.compareVersion("v0.10.0", "v0.2.0") > 0)
        assertTrue(AppUpdateManager.compareVersion("1.0.0", "0.9.9") > 0)
        assertTrue(AppUpdateManager.compareVersion("0.2.0", "0.2.0-rc1") > 0)
        assertTrue(AppUpdateManager.compareVersion("0.1.0", "0.1.1") < 0)
    }

    @Test
    fun parseSha256FromChecksumsMatchesTargetAsset() {
        val hashA = "a".repeat(64)
        val hashB = "b".repeat(64)
        val text = """
            # release checksums
            $hashA  flower-manager-v0.1.1-arm64.apk
            $hashB *flower-manager-v0.1.1-universal.apk
        """.trimIndent()

        assertEquals(
            hashA,
            AppUpdateManager.parseSha256FromChecksums(text, "flower-manager-v0.1.1-arm64.apk"),
        )
        assertEquals(
            hashB,
            AppUpdateManager.parseSha256FromChecksums(text, "flower-manager-v0.1.1-universal.apk"),
        )
        assertNull(
            AppUpdateManager.parseSha256FromChecksums(text, "other.apk"),
        )
    }

    @Test
    fun checkForUpdateReturnsUpToDateWhenVersionMatchesOrIsOlder() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "tag_name": "v0.1.0",
                      "body": "Initial release",
                      "html_url": "https://github.com/jiaaozhe/flower_manager/releases/tag/v0.1.0",
                      "draft": false,
                      "prerelease": false,
                      "assets": []
                    }
                    """.trimIndent(),
                ),
        )

        val manager = AppUpdateManager(
            updatesDir = updatesDir,
            latestReleaseUrl = server.url("/releases/latest").toString(),
        )
        val result = manager.checkForUpdate(currentVersion = "0.1.0")
        assertTrue(result is UpdateCheckResult.UpToDate)
        assertNull(manager.availableUpdate.value)
    }

    @Test
    fun checkForUpdateResolvesApkAndChecksumFromSumsFile() = runTest {
        val apkBytes = "fake-apk-payload-v0.1.1".toByteArray()
        val expectedHash = sha256Hex(apkBytes)
        val apkUrl = server.url("/download/flower-manager-v0.1.1-arm64.apk").toString()
        val sumsUrl = server.url("/download/SHA256SUMS.txt").toString()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "tag_name": "v0.1.1",
                      "body": "- 修复 WebDAV 密码空格问题",
                      "html_url": "https://github.com/jiaaozhe/flower_manager/releases/tag/v0.1.1",
                      "draft": false,
                      "prerelease": false,
                      "assets": [
                        {
                          "name": "flower-manager-v0.1.1-arm64.apk",
                          "browser_download_url": "$apkUrl",
                          "size": ${apkBytes.size}
                        },
                        {
                          "name": "SHA256SUMS.txt",
                          "browser_download_url": "$sumsUrl",
                          "size": 120
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("$expectedHash  flower-manager-v0.1.1-arm64.apk\n"),
        )

        val manager = AppUpdateManager(
            updatesDir = updatesDir,
            latestReleaseUrl = server.url("/releases/latest").toString(),
        )
        val result = manager.checkForUpdate(currentVersion = "0.1.0")
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val info = (result as UpdateCheckResult.UpdateAvailable).info
        assertEquals("0.1.1", info.versionName)
        assertEquals("flower-manager-v0.1.1-arm64.apk", info.assetName)
        assertEquals(expectedHash, info.expectedSha256)
        assertEquals(info, manager.availableUpdate.value)
    }

    @Test
    fun checkForUpdatePrefersAssetDigestFieldWhenAvailable() = runTest {
        val digestHex = "c".repeat(64)
        val apkUrl = server.url("/download/flower-manager-v0.2.0-arm64.apk").toString()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "tag_name": "v0.2.0",
                      "body": "New feature",
                      "html_url": "https://github.com/jiaaozhe/flower_manager/releases/tag/v0.2.0",
                      "draft": false,
                      "prerelease": false,
                      "assets": [
                        {
                          "name": "flower-manager-v0.2.0-arm64.apk",
                          "browser_download_url": "$apkUrl",
                          "size": 1024,
                          "digest": "sha256:$digestHex"
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val manager = AppUpdateManager(
            updatesDir = updatesDir,
            latestReleaseUrl = server.url("/releases/latest").toString(),
        )
        val result = manager.checkForUpdate(currentVersion = "0.1.0") as UpdateCheckResult.UpdateAvailable
        assertEquals(digestHex, result.info.expectedSha256)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun downloadApkVerifiesSha256AndReusesValidCache() = runTest {
        val payload = "signed-android-apk-content".toByteArray()
        val expectedHash = sha256Hex(payload)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(payload)),
        )

        val manager = AppUpdateManager(
            updatesDir = updatesDir,
            latestReleaseUrl = server.url("/releases/latest").toString(),
        )
        val info = ReleaseUpdateInfo(
            versionName = "0.1.1",
            tagName = "v0.1.1",
            releaseNotes = "",
            downloadUrl = server.url("/apk").toString(),
            htmlUrl = "https://github.com/jiaaozhe/flower_manager/releases/tag/v0.1.1",
            assetName = "flower-manager-v0.1.1-arm64.apk",
            sizeBytes = payload.size.toLong(),
            expectedSha256 = expectedHash,
        )

        var lastDownloaded = 0L
        val downloaded = manager.downloadApk(info) { done, _ -> lastDownloaded = done }
        assertTrue(downloaded.isFile)
        assertEquals(payload.size.toLong(), lastDownloaded)
        assertEquals(1, server.requestCount)

        // Second call reuses already-verified file without hitting network again
        val cached = manager.downloadApk(info)
        assertEquals(downloaded.absolutePath, cached.absolutePath)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun downloadApkRejectsTamperedPayloadAndCleansUp() = runTest {
        val payload = "tampered-apk-bytes".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(payload)),
        )

        val manager = AppUpdateManager(
            updatesDir = updatesDir,
            latestReleaseUrl = server.url("/releases/latest").toString(),
        )
        val info = ReleaseUpdateInfo(
            versionName = "0.1.1",
            tagName = "v0.1.1",
            releaseNotes = "",
            downloadUrl = server.url("/apk").toString(),
            htmlUrl = "https://github.com/jiaaozhe/flower_manager/releases/tag/v0.1.1",
            assetName = "flower-manager-v0.1.1-arm64.apk",
            sizeBytes = payload.size.toLong(),
            expectedSha256 = "0".repeat(64),
        )

        try {
            manager.downloadApk(info)
            fail("Expected IOException on SHA-256 mismatch")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("校验失败"))
        }

        assertFalse(File(updatesDir, "flower-manager-v0.1.1-arm64.apk").exists())
        assertFalse(File(updatesDir, "flower-manager-v0.1.1-arm64.apk.part").exists())
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
