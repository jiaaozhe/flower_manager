package com.flowermanager.data.backup

import com.flowermanager.data.db.GardenDatabase
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@Serializable
data class ManifestCounts(
    val plants: Int = 0,
    val careLogs: Int = 0,
    val photos: Int = 0,
    val fertilizers: Int = 0,
    val imageFiles: Int = 0,
)

@Serializable
data class BackupManifest(
    val version: Int = MANIFEST_VERSION,
    val app: String = APP_NAME,
    val createdAt: String = "",
    val dbSha256: String = "",
    val counts: ManifestCounts = ManifestCounts(),
) {
    companion object {
        const val MANIFEST_VERSION = 1
        const val APP_NAME = "flower-manager"
    }
}

data class BuiltArchive(
    val manifest: BackupManifest,
    val sizeBytes: Long,
)

data class StagedArchive(
    val manifest: BackupManifest,
    val dbFile: File,
    val imagesDir: File,
)

/**
 * Cross-platform backup archive builder and validator producing and consuming the exact
 * `flower-manager-YYYYMMDD-HHMMSS.zip` format (`manifest.json` + `flower_manager.db` + `images/`).
 */
object BackupArchive {
    private const val MAX_ARCHIVE_ENTRIES = 10_000
    private const val MAX_ENTRY_BYTES = 512L * 1024 * 1024

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun buildArchive(
        database: GardenDatabase,
        imagesDir: File,
        workDir: File,
        destZipFile: File,
    ): BuiltArchive {
        workDir.mkdirs()
        val snapshotFile = File(workDir, "flower_manager.db")
        database.snapshotTo(snapshotFile)

        val dbHash = sha256File(snapshotFile)
        val counts = database.counts()
        val imageFiles = listImageFiles(imagesDir)

        val manifest = BackupManifest(
            version = BackupManifest.MANIFEST_VERSION,
            app = BackupManifest.APP_NAME,
            createdAt = OffsetDateTime.now()
                .truncatedTo(ChronoUnit.SECONDS)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            dbSha256 = dbHash,
            counts = ManifestCounts(
                plants = counts.plants,
                careLogs = counts.careLogs,
                photos = counts.photos,
                fertilizers = counts.fertilizers,
                imageFiles = imageFiles.size,
            ),
        )
        val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)

        destZipFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(destZipFile))).use { zos ->
            // 1. manifest.json (DEFLATED)
            writeDeflatedBytes(zos, "manifest.json", manifestBytes)
            // 2. flower_manager.db (DEFLATED)
            writeDeflatedFile(zos, "flower_manager.db", snapshotFile)
            // 3. images/* (STORED since images are already compressed)
            for (img in imageFiles) {
                writeStoredFile(zos, "images/${img.name}", img)
            }
        }
        return BuiltArchive(manifest = manifest, sizeBytes = destZipFile.length())
    }

    fun extractAndValidateArchive(zipFile: File, stagingDir: File): StagedArchive {
        if (!zipFile.exists() || zipFile.length() == 0L) {
            throw IOException("备份压缩包为空或不存在")
        }
        val stagedDb = File(stagingDir, "flower_manager.db")
        val stagedImages = File(stagingDir, "images").apply { mkdirs() }

        var manifest: BackupManifest? = null
        var hasDb = false

        ZipFile(zipFile).use { zf ->
            var entryCount = 0
            val entries = zf.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                entryCount++
                if (entryCount > MAX_ARCHIVE_ENTRIES) {
                    throw IOException("备份文件条目数超出限制")
                }
                if (entry.isDirectory) continue
                if (entry.size > MAX_ENTRY_BYTES) {
                    throw IOException("备份内文件 ${entry.name} 体积过大")
                }

                val clean = normalizeEntryName(entry.name)
                if (clean.startsWith("/") || clean.startsWith("../") || clean == ".." || clean.contains("/../")) {
                    throw IOException("备份包含非法路径: ${entry.name}")
                }

                when {
                    clean == "manifest.json" -> {
                        val bytes = zf.getInputStream(entry).use { readLimited(it, 1024 * 1024) }
                        val parsed = runCatching {
                            json.decodeFromString<BackupManifest>(String(bytes, Charsets.UTF_8))
                        }.getOrElse { throw IOException("解析 manifest.json 失败: ${it.message}", it) }
                        if (parsed.version != BackupManifest.MANIFEST_VERSION ||
                            parsed.app != BackupManifest.APP_NAME
                        ) {
                            throw IOException("不支持的备份包格式或版本")
                        }
                        manifest = parsed
                    }

                    clean == "flower_manager.db" -> {
                        zf.getInputStream(entry).use { extractStreamToFile(it, stagedDb) }
                        hasDb = true
                    }

                    clean.startsWith("images/") -> {
                        val rel = clean.removePrefix("images/")
                        if (rel.isEmpty() || rel.contains("/") || rel == "." || rel == "..") {
                            throw IOException("备份图片路径无效: ${entry.name}")
                        }
                        zf.getInputStream(entry).use { extractStreamToFile(it, File(stagedImages, rel)) }
                    }
                }
            }
        }

        val resolvedManifest = manifest ?: throw IOException("备份包缺少 manifest.json")
        if (!hasDb) {
            throw IOException("备份包缺少 flower_manager.db")
        }

        val actualHash = sha256File(stagedDb)
        if (resolvedManifest.dbSha256.isNotEmpty() &&
            !actualHash.equals(resolvedManifest.dbSha256, ignoreCase = true)
        ) {
            throw IOException("数据库校验和不匹配，备份文件可能已损坏")
        }

        GardenDatabase.validateDatabaseFile(stagedDb)

        return StagedArchive(
            manifest = resolvedManifest,
            dbFile = stagedDb,
            imagesDir = stagedImages,
        )
    }

    private fun listImageFiles(imagesDir: File): List<File> {
        if (!imagesDir.exists() || !imagesDir.isDirectory) return emptyList()
        return imagesDir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.sortedBy { it.name }
            .orEmpty()
    }

    private fun writeDeflatedBytes(zos: ZipOutputStream, name: String, data: ByteArray) {
        val entry = ZipEntry(name).apply {
            method = ZipEntry.DEFLATED
            time = System.currentTimeMillis()
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    private fun writeDeflatedFile(zos: ZipOutputStream, name: String, file: File) {
        val entry = ZipEntry(name).apply {
            method = ZipEntry.DEFLATED
            time = file.lastModified()
        }
        zos.putNextEntry(entry)
        FileInputStream(file).use { it.copyTo(zos) }
        zos.closeEntry()
    }

    private fun writeStoredFile(zos: ZipOutputStream, name: String, file: File) {
        val crc = CRC32()
        var size = 0L
        BufferedInputStream(FileInputStream(file)).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                crc.update(buf, 0, read)
                size += read
            }
        }
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            this.size = size
            compressedSize = size
            this.crc = crc.value
            time = file.lastModified()
        }
        zos.putNextEntry(entry)
        FileInputStream(file).use { it.copyTo(zos) }
        zos.closeEntry()
    }

    private fun normalizeEntryName(raw: String): String {
        val slash = raw.replace('\\', '/')
        val parts = mutableListOf<String>()
        val leadingSlash = slash.startsWith("/")
        for (segment in slash.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> {
                    if (parts.isEmpty() || parts.last() == "..") parts += ".." else parts.removeAt(parts.lastIndex)
                }
                else -> parts += segment
            }
        }
        val joined = parts.joinToString("/")
        return if (leadingSlash) "/$joined" else joined
    }

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw IOException("manifest.json 体积超出限制")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun extractStreamToFile(input: InputStream, dest: File) {
        dest.parentFile?.mkdirs()
        var total = 0L
        try {
            BufferedOutputStream(FileOutputStream(dest)).use { out ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_ENTRY_BYTES) {
                        throw IOException("备份条目解压超出体积限制")
                    }
                    out.write(buf, 0, read)
                }
            }
        } catch (t: Throwable) {
            dest.delete()
            throw t
        }
    }
}
