package com.flowermanager.data

import android.graphics.Bitmap
import android.graphics.Color
import com.flowermanager.data.matting.U2NetMattingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class U2NetMattingPrePostTest {

    @Test
    fun letterboxAndPreprocessProduceExpectedShapeAndValues() {
        val box = U2NetMattingEngine.computeLetterbox(640, 320)
        assertEquals(0, box.left)
        assertEquals(80, box.top)
        assertEquals(320, box.newW)
        assertEquals(160, box.newH)

        val src = Bitmap.createBitmap(640, 320, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(45, 95, 63))
        }
        val (nchw, computedBox) = U2NetMattingEngine.preprocess(src)
        assertEquals(3 * 320 * 320, nchw.size)
        assertEquals(box, computedBox)
        assertTrue(nchw.any { it != 0f })
        src.recycle()
    }

    @Test
    fun postprocessMapsLetterboxedMaskBackToOriginalResolution() {
        val src = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(45, 95, 63))
        }
        val box = U2NetMattingEngine.computeLetterbox(200, 100)
        val mask = FloatArray(320 * 320) { idx ->
            val y = idx / 320
            val x = idx % 320
            // Foreground square in the center of the letterboxed image
            if (x in 120..200 && y in 120..200) 0.95f else 0.02f
        }
        val out = U2NetMattingEngine.postprocess(src, mask, box)
        assertEquals(200, out.width)
        assertEquals(100, out.height)

        val centerAlpha = Color.alpha(out.getPixel(100, 50))
        val cornerAlpha = Color.alpha(out.getPixel(2, 2))
        assertTrue("Center should be opaque, got $centerAlpha", centerAlpha > 200)
        assertTrue("Corner should be transparent, got $cornerAlpha", cornerAlpha < 30)

        src.recycle()
        out.recycle()
    }
}
