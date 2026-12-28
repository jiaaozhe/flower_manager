package com.flowermanager.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.flowermanager.BuildConfig
import com.flowermanager.data.prefs.AppPrefsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
internal data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = 0L,
    val digest: String? = null,
)

data class ReleaseUpdateInfo(
    val versionName: String,
    val tagName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val assetName: String,
    val sizeBytes: Long,
    val expectedSha256: String?,
)

sealed class UpdateCheckResult {
    data object UpToDate : UpdateCheckResult()
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult()
}

class AppUpdateManager(
    private val updatesDir: File,
    private val prefsStore: AppPrefsStore? = null,
    private val latestReleaseUrl: String = DEFAULT_LATEST_RELEASE_URL,
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    constructor(context: Context, prefsStore: AppPrefsStore) : this(
        updatesDir = File(context.applicationContext.cacheDir, "updates"),
        prefsStore = prefsStore,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val _availableUpdate = MutableStateFlow<ReleaseUpdateInfo?>(null)
    val availableUpdate: StateFlow<ReleaseUpdateInfo?> = _availableUpdate.asStateFlow()

    suspend fun checkSilentlyIfDue(
        currentVersion: String = BuildConfig.VERSION_NAME,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val lastCheck = prefsStore?.current()?.lastUpdateCheckEpochMs ?: 0L
        if (nowMs - lastCheck < SILENT_CHECK_INTERVAL_MS) return
        runCatching { checkForUpdate(currentVersion, nowMs) }
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
        nowMs: Long = System.currentTimeMillis(),
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(latestReleaseUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", userAgent(currentVersion))
            .get()
            .build()

        val release = httpClient.newCall(request).execute().use { response ->
            when {
                response.code == 404 -> throw IOException("暂无已发布版本")
                response.code == 403 || response.code == 429 ->
                    throw IOException("GitHub 访问受限，请稍后再试或使用浏览器检查")
                !response.isSuccessful ->
                    throw IOException("检查更新失败（HTTP ${response.code}）")
            }
            val payload = response.body?.string().orEmpty()
            if (payload.isBlank()) throw IOException("未获取到版本信息")
            json.decodeFromString(GitHubReleaseDto.serializer(), payload)
        }

        prefsStore?.saveLastUpdateCheckEpochMs(nowMs)

        if (release.draft || release.prerelease || release.tagName.isBlank()) {
            _availableUpdate.value = null
            return@withContext UpdateCheckResult.UpToDate
        }

        val remoteVersion = normalizeVersion(release.tagName)
        if (compareVersion(remoteVersion, currentVersion) <= 0) {
            _availableUpdate.value = null
            wipeUpdatesDir()
            return@withContext UpdateCheckResult.UpToDate
        }

        val apkAssets = release.assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.downloadUrl.isNotBlank()
        }
        val apkAsset = apkAssets.firstOrNull { it.name.contains("arm64", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
            ?: throw IOException("新版本尚未上传安装包")

        val expectedSha256 = extractSha256Digest(apkAsset.digest)
            ?: fetchChecksumFromSumsAsset(release.assets, apkAsset.name, currentVersion)

        val info = ReleaseUpdateInfo(
            versionName = remoteVersion,
            tagName = release.tagName,
            releaseNotes = release.body.trim(),
            downloadUrl = apkAsset.downloadUrl,
            htmlUrl = release.htmlUrl.ifBlank { DEFAULT_RELEASES_PAGE_URL },
            assetName = apkAsset.name,
            sizeBytes = apkAsset.size,
            expectedSha256 = expectedSha256,
        )
        _availableUpdate.value = info
        UpdateCheckResult.UpdateAvailable(info)
    }

    suspend fun downloadApk(
        info: ReleaseUpdateInfo,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        if (!updatesDir.exists()) updatesDir.mkdirs()

        val safeName = File(info.assetName).name.ifBlank { "flower-manager-update.apk" }
        val targetFile = File(updatesDir, safeName)

        // Reuse an already-downloaded and SHA-256 verified APK (e.g. after returning from install permission settings)
        if (targetFile.isFile && targetFile.length() > 0L && info.expectedSha256 != null) {
            if (sha256OfFile(targetFile).equals(info.expectedSha256, ignoreCase = true)) {
                val size = targetFile.length()
                onProgress(size, size)
                return@withContext targetFile
            }
        }

        val partFile = File(updatesDir, "$safeName.part")
        if (partFile.exists()) partFile.delete()

        val request = Request.Builder()
            .url(info.downloadUrl)
            .header("User-Agent", userAgent(BuildConfig.VERSION_NAME))
            .get()
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("下载安装包失败（HTTP ${response.code}）")
                }
                val body = response.body ?: throw IOException("下载响应为空")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: info.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastReportAt = 0L

                onProgress(0L, totalBytes)
                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportAt >= 100L) {
                                lastReportAt = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                val actualSha256 = digest.digest().toHexString()
                if (info.expectedSha256 != null && !actualSha256.equals(info.expectedSha256, ignoreCase = true)) {
                    throw IOException("安装包校验失败，请重试或通过浏览器下载")
                }
            }

            if (targetFile.exists() && !targetFile.delete()) {
                throw IOException("无法清理旧安装包缓存")
            }
            if (!partFile.renameTo(targetFile)) {
                throw IOException("保存安装包失败")
            }

            val finalSize = targetFile.length()
            onProgress(finalSize, finalSize)
            targetFile
        } catch (t: Throwable) {
            if (partFile.exists()) partFile.delete()
            throw t
        }
    }

    fun cleanupStaleApks(nowMs: Long = System.currentTimeMillis()) {
        if (!updatesDir.isDirectory) return
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".part") || nowMs - file.lastModified() > STALE_APK_MAX_AGE_MS) {
                file.delete()
            }
        }
    }

    private fun wipeUpdatesDir() {
        if (!updatesDir.isDirectory) return
        updatesDir.listFiles()?.forEach { it.delete() }
    }

    private fun fetchChecksumFromSumsAsset(
        assets: List<GitHubAssetDto>,
        apkAssetName: String,
        currentVersion: String,
    ): String? {
        val sumsAsset = assets.firstOrNull {
            it.name.equals("SHA256SUMS.txt", ignoreCase = true) && it.downloadUrl.isNotBlank()
        } ?: return null

        return runCatching {
            val req = Request.Builder()
                .url(sumsAsset.downloadUrl)
                .header("User-Agent", userAgent(currentVersion))
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                parseSha256FromChecksums(resp.body?.string().orEmpty(), apkAssetName)
            }
        }.getOrNull()
    }

    companion object {
        const val GITHUB_OWNER = "jiaaozhe"
        const val GITHUB_REPO = "flower_manager"
        const val DEFAULT_LATEST_RELEASE_URL =
            "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
        const val DEFAULT_RELEASES_PAGE_URL =
            "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
        const val SILENT_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private const val STALE_APK_MAX_AGE_MS = 6L * 60L * 60L * 1000L

        private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")

        private fun userAgent(version: String): String = "flower-manager-android/$version"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V")

        /**
         * Compares two version strings supporting both 2-part (0.1) and 3-part (0.1.0) versions,
         * with optional leading 'v' and optional '-prerelease' suffix.
         */
        fun compareVersion(a: String, b: String): Int {
            val parsedA = parseVersion(a)
            val parsedB = parseVersion(b)
            for (i in 0 until 3) {
                val diff = parsedA.parts[i].compareTo(parsedB.parts[i])
                if (diff != 0) return diff
            }
            return when {
                parsedA.prerelease == null && parsedB.prerelease != null -> 1
                parsedA.prerelease != null && parsedB.prerelease == null -> -1
                parsedA.prerelease != null && parsedB.prerelease != null ->
                    parsedA.prerelease.compareTo(parsedB.prerelease)
                else -> 0
            }
        }

        private data class ParsedVersion(
            val parts: IntArray,
            val prerelease: String?,
        )

        private fun parseVersion(raw: String): ParsedVersion {
            val clean = normalizeVersion(raw).substringBefore('+')
            val dashIdx = clean.indexOf('-')
            val core = if (dashIdx >= 0) clean.substring(0, dashIdx) else clean
            val prerelease = if (dashIdx >= 0) clean.substring(dashIdx + 1).ifBlank { null } else null
            val tokens = core.split('.')
            val parts = IntArray(3) { idx ->
                tokens.getOrNull(idx)?.toIntOrNull() ?: 0
            }
            return ParsedVersion(parts, prerelease)
        }

        fun extractSha256Digest(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val candidate = raw.trim().removePrefix("sha256:").removePrefix("SHA256:").trim()
            return candidate.lowercase().takeIf { SHA256_HEX_REGEX.matches(it) }
        }

        fun parseSha256FromChecksums(checksumsText: String, assetName: String): String? {
            val targetName = File(assetName).name
            checksumsText.lineSequence().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
                val parts = trimmed.split(Regex("\\s+"), limit = 2)
                if (parts.size != 2) return@forEach
                val hash = extractSha256Digest(parts[0]) ?: return@forEach
                val fileName = File(parts[1].trim().removePrefix("*")).name
                if (fileName == targetName) return hash
            }
            return null
        }

        fun canInstallPackages(context: Context): Boolean =
            context.packageManager.canRequestPackageInstalls()

        fun buildUnknownSourcesSettingsIntent(context: Context): Intent =
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun buildInstallIntent(context: Context, apkFile: File): Intent {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        fun buildBrowserIntent(url: String): Intent =
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private fun sha256OfFile(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().toHexString()
        }

        private fun ByteArray.toHexString(): String =
            joinToString(separator = "") { "%02x".format(it) }
    }
}
