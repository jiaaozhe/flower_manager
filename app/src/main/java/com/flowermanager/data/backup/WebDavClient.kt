package com.flowermanager.data.backup

import android.util.Xml
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

data class RemoteBackup(
    val name: String,
    val size: Long,
    val modifiedAt: String,
)

class WebDavException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Streaming RFC 4918 WebDAV client built on OkHttp 4 + XmlPullParser.
 * Supports Jianguoyun (坚果云), Nextcloud, Synology, AList, and standard WebDAV servers.
 */
class WebDavClient(
    rawUrl: String,
    remoteDir: String,
    private val username: String,
    private val password: String,
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    private val baseUrl: HttpUrl
    private val dirSegments: List<String>

    init {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            throw WebDavException("WebDAV 地址不能为空")
        }
        val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        val parsed = normalized.toHttpUrlOrNull()
        if (parsed == null || (parsed.scheme != "http" && parsed.scheme != "https")) {
            throw WebDavException("WebDAV 地址格式无效，需以 http:// 或 https:// 开头")
        }
        baseUrl = parsed
        dirSegments = cleanRemoteDirSegments(remoteDir)
    }

    private fun resolveUrl(segments: List<String>, trailingSlash: Boolean): HttpUrl {
        val builder = baseUrl.newBuilder()
        // Base URL already ends with '/' so remove any trailing empty path segment before appending
        val existingSegments = baseUrl.pathSegments.filter { it.isNotEmpty() }
        builder.encodedPath("/")
        for (seg in existingSegments) {
            builder.addPathSegment(seg)
        }
        for (seg in segments) {
            if (seg.isNotEmpty()) builder.addPathSegment(seg)
        }
        if (trailingSlash) {
            builder.addPathSegment("")
        }
        return builder.build()
    }

    private fun newRequest(method: String, target: HttpUrl, body: RequestBody? = null): Request.Builder {
        val builder = Request.Builder()
            .url(target)
            .method(method, body)
            .header("User-Agent", "flower-manager-android/1.0")
        if (username.isNotEmpty() || password.isNotEmpty()) {
            builder.header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
        }
        return builder
    }

    fun testConnection() {
        val rootUrl = resolveUrl(emptyList(), trailingSlash = true)
        val req = newRequest("PROPFIND", rootUrl, PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
            .header("Depth", "0")
            .build()
        execute(req, "连接测试") { code, bodyText ->
            if (code != 207 && code != 200) {
                throw describeStatus("连接测试", code, bodyText)
            }
        }
        ensureDir()
        listBackups()
    }

    fun ensureDir() {
        if (dirSegments.isEmpty()) return
        for (i in 1..dirSegments.size) {
            val target = resolveUrl(dirSegments.subList(0, i), trailingSlash = true)
            val req = newRequest("MKCOL", target, null).build()
            execute(req, "创建目录") { code, bodyText ->
                when (code) {
                    200, 201, 204, 301, 302, 405 -> Unit
                    else -> throw describeStatus("创建目录", code, bodyText)
                }
            }
        }
    }

    fun listBackups(): List<RemoteBackup> {
        val dirUrl = resolveUrl(dirSegments, trailingSlash = true)
        val req = newRequest("PROPFIND", dirUrl, PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
            .header("Depth", "1")
            .build()
        return try {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return emptyList()
                val xmlText = resp.body?.string().orEmpty()
                if (resp.code != 207 && resp.code != 200) {
                    throw describeStatus("获取备份列表", resp.code, xmlText)
                }
                parsePropfindBackups(xmlText)
            }
        } catch (e: WebDavException) {
            throw e
        } catch (e: IOException) {
            throw WebDavException("连接 WebDAV 失败: ${e.message}", e)
        }
    }

    fun uploadFile(filename: String, localFile: File) {
        if (!isValidBackupFilename(filename)) {
            throw WebDavException("无效的备份文件名")
        }
        ensureDir()
        val target = resolveUrl(dirSegments + filename, trailingSlash = false)
        val req = newRequest("PUT", target, localFile.asRequestBody(ZIP_MEDIA_TYPE)).build()
        execute(req, "上传备份") { code, bodyText ->
            if (code != 200 && code != 201 && code != 204) {
                throw describeStatus("上传备份", code, bodyText)
            }
        }
    }

    fun downloadFile(filename: String, destFile: File) {
        if (!isValidBackupFilename(filename)) {
            throw WebDavException("无效的备份文件名")
        }
        val target = resolveUrl(dirSegments + filename, trailingSlash = false)
        val req = newRequest("GET", target, null).build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code != 200) {
                    val bodyText = resp.body?.string().orEmpty()
                    throw describeStatus("下载备份", resp.code, bodyText)
                }
                val stream = resp.body?.byteStream()
                    ?: throw WebDavException("下载备份失败：响应体为空")
                destFile.parentFile?.mkdirs()
                try {
                    FileOutputStream(destFile).use { out ->
                        stream.copyTo(out)
                    }
                } catch (t: Throwable) {
                    destFile.delete()
                    throw t
                }
            }
        } catch (e: WebDavException) {
            throw e
        } catch (e: IOException) {
            throw WebDavException("下载 WebDAV 备份失败: ${e.message}", e)
        }
    }

    fun deleteFile(filename: String) {
        if (!isValidBackupFilename(filename)) {
            throw WebDavException("无效的备份文件名")
        }
        val target = resolveUrl(dirSegments + filename, trailingSlash = false)
        val req = newRequest("DELETE", target, null).build()
        execute(req, "删除备份") { code, bodyText ->
            if (code != 200 && code != 204 && code != 404) {
                throw describeStatus("删除备份", code, bodyText)
            }
        }
    }

    private fun execute(request: Request, action: String, handler: (Int, String) -> Unit) {
        try {
            httpClient.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                handler(resp.code, text)
            }
        } catch (e: WebDavException) {
            throw e
        } catch (e: IOException) {
            throw WebDavException("WebDAV ${action}失败: ${e.message}", e)
        }
    }

    private fun describeStatus(action: String, code: Int, body: String): WebDavException {
        return when (code) {
            401 -> WebDavException("WebDAV 认证失败，请检查用户名和密码（或应用专用密码）")
            403 -> WebDavException("WebDAV 无访问权限，请检查账号权限或远端路径")
            404 -> WebDavException("WebDAV 路径不存在 (404)")
            507 -> WebDavException("WebDAV 存储空间不足")
            else -> {
                val snippet = body.trim().take(160)
                if (snippet.isNotEmpty()) {
                    WebDavException("WebDAV ${action}失败 ($code): $snippet")
                } else {
                    WebDavException("WebDAV ${action}失败 (HTTP $code)")
                }
            }
        }
    }

    companion object {
        private val BACKUP_FILENAME_REGEX = Regex("""^flower-manager-\d{8}-\d{6}\.zip$""")
        private val XML_MEDIA_TYPE = "application/xml; charset=utf-8".toMediaType()
        private val ZIP_MEDIA_TYPE = "application/zip".toMediaType()

        private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:">
  <d:prop>
    <d:resourcetype/>
    <d:getcontentlength/>
    <d:getlastmodified/>
  </d:prop>
</d:propfind>"""

        fun isValidBackupFilename(name: String): Boolean = BACKUP_FILENAME_REGEX.matches(name)

        fun cleanRemoteDir(dir: String): String = cleanRemoteDirSegments(dir).joinToString("/")

        fun cleanRemoteDirSegments(dir: String): List<String> =
            dir.trim()
                .replace('\\', '/')
                .split('/')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "." && it != ".." }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.MINUTES)
            .writeTimeout(5, TimeUnit.MINUTES)
            .followRedirects(true)
            .build()

        internal fun parsePropfindBackups(xmlText: String): List<RemoteBackup> {
            data class DavEntry(
                var href: String = "",
                var size: Long = 0L,
                var modifiedAt: String = "",
                var isCollection: Boolean = false,
            )

            val entries = mutableListOf<DavEntry>()
            val cleanedXml = xmlText.trimStart('\uFEFF').trim()
            if (cleanedXml.isEmpty()) return emptyList()
            val parser = Xml.newPullParser()
            try {
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                parser.setInput(StringReader(cleanedXml))

                var current: DavEntry? = null
                var activeTag: String? = null
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            val local = parser.name.lowercase()
                            when (local) {
                                "response" -> {
                                    current = DavEntry().also { entries += it }
                                }
                                "collection" -> {
                                    current?.isCollection = true
                                }
                                "href", "getcontentlength", "getlastmodified" -> {
                                    activeTag = local
                                }
                            }
                        }
                        XmlPullParser.TEXT -> {
                            val text = parser.text?.trim().orEmpty()
                            val target = current
                            if (target != null && text.isNotEmpty()) {
                                when (activeTag) {
                                    "href" -> target.href += text
                                    "getcontentlength" -> target.size = text.toLongOrNull() ?: target.size
                                    "getlastmodified" -> target.modifiedAt = normalizeWebDavTime(text)
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            val local = parser.name.lowercase()
                            if (local == "response") current = null
                            if (local == activeTag) activeTag = null
                        }
                    }
                    event = parser.next()
                }
            } catch (e: Exception) {
                throw WebDavException("解析 WebDAV 目录响应失败: ${e.message}", e)
            }

            val seen = mutableSetOf<String>()
            val backups = mutableListOf<RemoteBackup>()
            for (entry in entries) {
                if (entry.isCollection || entry.href.isEmpty()) continue
                val hrefPath = runCatching { URI(entry.href).rawPath }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?: entry.href
                if (hrefPath.endsWith("/")) continue
                val rawBase = hrefPath.substringAfterLast('/')
                val decoded = runCatching { URLDecoder.decode(rawBase, "UTF-8") }.getOrDefault(rawBase)
                if (!isValidBackupFilename(decoded) || !seen.add(decoded)) continue
                backups += RemoteBackup(
                    name = decoded,
                    size = entry.size,
                    modifiedAt = entry.modifiedAt,
                )
            }
            return backups.sortedByDescending { it.name }
        }

        private fun normalizeWebDavTime(raw: String): String {
            runCatching {
                ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME)
                    .withZoneSameInstant(ZoneOffset.UTC)
                    .format(DateTimeFormatter.ISO_INSTANT)
            }.getOrNull()?.let { return it }

            runCatching {
                OffsetDateTime.parse(raw)
                    .withOffsetSameInstant(ZoneOffset.UTC)
                    .format(DateTimeFormatter.ISO_INSTANT)
            }.getOrNull()?.let { return it }

            return raw
        }
    }
}
