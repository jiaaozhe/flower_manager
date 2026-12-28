package com.flowermanager

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowermanager.data.matting.U2NetMattingEngine
import com.flowermanager.data.prefs.SecretStringCipher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class OnDeviceHardwareInstrumentedTest {

    @Test
    fun androidKeystoreAesGcmEncryptsAndDecryptsSecret() {
        val secret = "app-specific-webdav-password-2026!"
        val encrypted = SecretStringCipher.encrypt(secret)
        assertTrue("Expected hardware Keystore GCM ciphertext, got: $encrypted", encrypted.startsWith("gcm:"))
        val decrypted = SecretStringCipher.decrypt(encrypted)
        assertEquals(secret, decrypted)
    }

    @Test
    fun u2netpOnnxRunsOfflineOnRealDeviceAndProducesAlphaCutout() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val imagesDir = File(context.filesDir, "images")
        val realPhoto = imagesDir.listFiles()?.firstOrNull { it.isFile && it.extension.lowercase() == "jpg" }

        val src = if (realPhoto != null) {
            BitmapFactory.decodeFile(realPhoto.path)
        } else {
            // Fallback synthetic potted plant shape on plain background
            Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888).apply {
                val c = Canvas(this)
                c.drawColor(Color.WHITE)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(45, 95, 63) }
                c.drawCircle(240f, 300f, 130f, p)
            }
        }

        val engine = U2NetMattingEngine(context)
        val t0 = System.currentTimeMillis()
        val result = try {
            engine.removeBackground(src)
        } finally {
            engine.close()
        }
        val elapsedMs = System.currentTimeMillis() - t0
        Log.i("FlowerMattingTest", "u2netp inference on ${src.width}x${src.height} took ${elapsedMs}ms")

        assertEquals(src.width, result.width)
        assertEquals(src.height, result.height)

        val pixels = IntArray(result.width * result.height)
        result.getPixels(pixels, 0, result.width, 0, 0, result.width, result.height)
        val opaqueCount = pixels.count { Color.alpha(it) > 200 }
        val transparentCount = pixels.count { Color.alpha(it) < 30 }
        val total = pixels.size

        Log.i(
            "FlowerMattingTest",
            "opaque=$opaqueCount (${opaqueCount * 100 / total}%), transparent=$transparentCount (${transparentCount * 100 / total}%)",
        )
        assertTrue("Expected non-trivial foreground pixels, got $opaqueCount", opaqueCount > total / 50)
        assertTrue("Expected non-trivial background cutout pixels, got $transparentCount", transparentCount > total / 50)

        src.recycle()
        result.recycle()
    }
}
