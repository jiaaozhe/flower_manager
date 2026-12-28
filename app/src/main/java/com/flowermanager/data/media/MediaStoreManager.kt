package com.flowermanager.data.media

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.SecureRandom
import kotlin.math.max
import kotlin.math.roundToInt

class MediaStoreManager(
    val rootDir: File,
) {
    val imagesDir: File = File(rootDir, "images")
    private val random = SecureRandom()
    private val rootNormalizedPath: String

    init {
        imagesDir.mkdirs()
        rootNormalizedPath = rootDir.canonicalFile.path
    }

    /**
     * Pure in-memory path resolution with traversal guard (zero filesystem syscalls on UI thread).
     */
    fun resolveImageFile(relativePath: String?): File? {
        val raw = relativePath?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val normalized = raw.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty() || normalized == "." || normalized.contains("..")) return null
        val segments = normalized.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
        return File(rootNormalizedPath, normalized)
    }

    fun readClampedAspectRatio(file: File): Float {
        if (!file.exists()) return 4f / 3f
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                (opts.outWidth.toFloat() / opts.outHeight.toFloat()).coerceIn(0.65f, 1.45f)
            } else {
                4f / 3f
            }
        }.getOrDefault(4f / 3f)
    }

    fun deleteRelativeFile(relativePath: String?) {
        val file = resolveImageFile(relativePath) ?: return
        if (file.exists()) {
            file.delete()
        }
    }

    fun decodeOrientedBitmap(
        contentResolver: ContentResolver,
        uri: Uri,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
    ): Bitmap {
        val orientation = contentResolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw IOException("无法读取所选图片")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("无效的图片文件")
        }

        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IOException("图片解码失败")

        val rotated = applyExifOrientation(decoded, orientation)
        if (rotated !== decoded) decoded.recycle()

        val scaled = scaleDownIfNeeded(rotated, maxDimension)
        if (scaled !== rotated) rotated.recycle()
        return scaled
    }

    fun decodeFileBitmap(file: File, maxDimension: Int = DEFAULT_MAX_DIMENSION): Bitmap {
        val orientation = runCatching {
            ExifInterface(file).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("无效的图片文件")
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.path, decodeOpts)
            ?: throw IOException("图片解码失败")
        val rotated = applyExifOrientation(decoded, orientation)
        if (rotated !== decoded) decoded.recycle()
        val scaled = scaleDownIfNeeded(rotated, maxDimension)
        if (scaled !== rotated) rotated.recycle()
        return scaled
    }

    fun saveBitmap(
        bitmap: Bitmap,
        prefix: String,
        asPng: Boolean = false,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY,
    ): String {
        imagesDir.mkdirs()
        val resized = scaleDownIfNeeded(bitmap, maxDimension)
        val ext = if (asPng) "png" else "jpg"
        val filename = "${prefix}_${randomHex(4)}.$ext"
        val target = File(imagesDir, filename)
        try {
            FileOutputStream(target).use { out ->
                val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                val quality = if (asPng) 100 else jpegQuality
                if (!resized.compress(format, quality, out)) {
                    throw IOException("图片压缩写入失败")
                }
            }
        } catch (t: Throwable) {
            target.delete()
            throw t
        } finally {
            if (resized !== bitmap) resized.recycle()
        }
        return "images/$filename"
    }

    fun importFileToImages(
        sourceFile: File,
        prefix: String,
        keepPng: Boolean = false,
    ): String {
        val bitmap = decodeFileBitmap(sourceFile)
        return try {
            saveBitmap(bitmap, prefix = prefix, asPng = keepPng)
        } finally {
            bitmap.recycle()
        }
    }

    fun saveDraftBitmap(
        cacheDir: File,
        bitmap: Bitmap,
        asPng: Boolean,
    ): File {
        val dir = File(cacheDir, "draft_photos").apply { mkdirs() }
        val ext = if (asPng) "png" else "jpg"
        val file = File(dir, "draft_${System.currentTimeMillis()}_${randomHex(3)}.$ext")
        FileOutputStream(file).use { out ->
            val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            bitmap.compress(format, if (asPng) 100 else DEFAULT_JPEG_QUALITY, out)
        }
        return file
    }

    fun createCameraCaptureFile(cacheDir: File): File {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        return File(dir, "capture_${System.currentTimeMillis()}_${randomHex(2)}.jpg")
    }

    private fun randomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DEFAULT_MAX_DIMENSION = 1200
        const val DEFAULT_JPEG_QUALITY = 80

        fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
            var sample = 1
            val longest = max(width, height)
            while (longest / (sample * 2) >= maxDim) {
                sample *= 2
            }
            return sample
        }

        fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
            val w = bitmap.width
            val h = bitmap.height
            val longest = max(w, h)
            if (longest <= maxDim) return bitmap
            val scale = maxDim.toFloat() / longest.toFloat()
            val newW = max(1, (w * scale).roundToInt())
            val newH = max(1, (h * scale).roundToInt())
            return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        }

        private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.preScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.preScale(-1f, 1f)
                }
                else -> return bitmap
            }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    }
}
