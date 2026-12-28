package com.flowermanager.data.matting

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.roundToInt

data class LetterboxSpec(
    val left: Int,
    val top: Int,
    val newW: Int,
    val newH: Int,
    val origW: Int,
    val origH: Int,
)

/**
 * 100% offline, GMS-free on-device photo matting engine powered by ONNX Runtime Android
 * and the bundled `u2netp.onnx` (~4.5 MB) saliency segmentation model.
 */
class U2NetMattingEngine(
    private val context: Context,
) {
    private val mutex = Mutex()

    @Volatile
    private var session: OrtSession? = null
    private var inputName: String = "input.1"
    private var outputName: String = "1959"

    suspend fun removeBackground(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        mutex.withLock {
            val ortSession = ensureSession()
            val env = OrtEnvironment.getEnvironment()
            val (inputData, box) = preprocess(source)
            val shape = longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())

            OnnxTensor.createTensor(env, FloatBuffer.wrap(inputData), shape).use { inputTensor ->
                ortSession.run(mapOf(inputName to inputTensor), setOf(outputName)).use { result ->
                    val outTensor = result[0] as OnnxTensor
                    val buf = outTensor.floatBuffer
                    val mask = FloatArray(buf.remaining())
                    buf.get(mask)
                    postprocess(source, mask, box)
                }
            }
        }
    }

    private fun ensureSession(): OrtSession {
        session?.let { return it }
        val modelFile = ensureModelExtracted()
        val env = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val created = env.createSession(modelFile.path, options)
        inputName = created.inputNames.firstOrNull() ?: "input.1"
        // In u2netp.onnx / u2net.onnx, the first output (1959) is the fused outconv saliency map (d0).
        outputName = created.outputNames.firstOrNull() ?: "1959"
        session = created
        return created
    }

    private fun ensureModelExtracted(): File {
        val modelDir = File(context.filesDir, "models").apply { mkdirs() }
        val modelFile = File(modelDir, MODEL_ASSET_NAME)
        if (modelFile.exists() && modelFile.length() > 1_000_000L) {
            return modelFile
        }
        val tmp = File(modelDir, "$MODEL_ASSET_NAME.tmp")
        context.assets.open(MODEL_ASSET_NAME).use { input ->
            FileOutputStream(tmp).use { output ->
                input.copyTo(output)
            }
        }
        if (modelFile.exists()) modelFile.delete()
        if (!tmp.renameTo(modelFile)) {
            tmp.copyTo(modelFile, overwrite = true)
            tmp.delete()
        }
        return modelFile
    }

    fun close() {
        runCatching { session?.close() }
        session = null
    }

    companion object {
        const val INPUT_SIZE = 320
        private const val MODEL_ASSET_NAME = "u2netp.onnx"
        private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

        fun computeLetterbox(origW: Int, origH: Int, targetSize: Int = INPUT_SIZE): LetterboxSpec {
            require(origW > 0 && origH > 0) { "无效的图片尺寸" }
            val scale = targetSize.toDouble() / max(origW, origH).toDouble()
            val newW = max(1, (origW * scale).roundToInt())
            val newH = max(1, (origH * scale).roundToInt())
            val left = (targetSize - newW) / 2
            val top = (targetSize - newH) / 2
            return LetterboxSpec(left, top, newW, newH, origW, origH)
        }

        fun preprocess(source: Bitmap): Pair<FloatArray, LetterboxSpec> {
            val box = computeLetterbox(source.width, source.height, INPUT_SIZE)
            val canvasBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(canvasBitmap)
                canvas.drawColor(Color.BLACK)
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                val srcRect = Rect(0, 0, source.width, source.height)
                val dstRect = Rect(box.left, box.top, box.left + box.newW, box.top + box.newH)
                canvas.drawBitmap(source, srcRect, dstRect, paint)

                val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
                canvasBitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

                val plane = INPUT_SIZE * INPUT_SIZE
                val nchw = FloatArray(3 * plane)
                for (i in pixels.indices) {
                    val px = pixels[i]
                    val r = ((px ushr 16) and 0xFF) / 255f
                    val g = ((px ushr 8) and 0xFF) / 255f
                    val b = (px and 0xFF) / 255f
                    nchw[i] = (r - MEAN[0]) / STD[0]
                    nchw[plane + i] = (g - MEAN[1]) / STD[1]
                    nchw[2 * plane + i] = (b - MEAN[2]) / STD[2]
                }
                return nchw to box
            } finally {
                canvasBitmap.recycle()
            }
        }

        fun postprocess(source: Bitmap, rawMask: FloatArray, box: LetterboxSpec): Bitmap {
            val plane = INPUT_SIZE * INPUT_SIZE
            require(rawMask.size >= plane) { "抠图掩码尺寸异常" }

            var minVal = Float.POSITIVE_INFINITY
            var maxVal = Float.NEGATIVE_INFINITY
            for (i in 0 until plane) {
                val v = rawMask[i]
                if (v < minVal) minVal = v
                if (v > maxVal) maxVal = v
            }
            val range = maxVal - minVal

            val fullMaskPixels = IntArray(plane)
            for (i in 0 until plane) {
                val norm = if (range > 1e-4f) {
                    ((rawMask[i] - minVal) / range).coerceIn(0f, 1f)
                } else {
                    rawMask[i].coerceIn(0f, 1f)
                }
                val alpha = (norm * 255f).roundToInt().coerceIn(0, 255)
                fullMaskPixels[i] = (alpha shl 24) or 0x00FFFFFF
            }

            val fullMaskBitmap = Bitmap.createBitmap(
                fullMaskPixels,
                INPUT_SIZE,
                INPUT_SIZE,
                Bitmap.Config.ARGB_8888,
            )
            val croppedMask = Bitmap.createBitmap(
                fullMaskBitmap,
                box.left,
                box.top,
                box.newW,
                box.newH,
            )
            val scaledMask = Bitmap.createScaledBitmap(croppedMask, box.origW, box.origH, true)

            val totalPixels = box.origW * box.origH
            val srcPixels = IntArray(totalPixels)
            val maskPixels = IntArray(totalPixels)
            source.getPixels(srcPixels, 0, box.origW, 0, 0, box.origW, box.origH)
            scaledMask.getPixels(maskPixels, 0, box.origW, 0, 0, box.origW, box.origH)

            val outPixels = IntArray(totalPixels)
            for (i in 0 until totalPixels) {
                val alpha = maskPixels[i] ushr 24
                outPixels[i] = (alpha shl 24) or (srcPixels[i] and 0x00FFFFFF)
            }

            fullMaskBitmap.recycle()
            croppedMask.recycle()
            scaledMask.recycle()

            return Bitmap.createBitmap(outPixels, box.origW, box.origH, Bitmap.Config.ARGB_8888)
        }
    }
}
