package android.graphics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * android.graphics is here so extensions that mention it load (HotSpot loads the classes a method's types name when
 * it verifies it). The value classes work and a paint can be set up, as extensions do in their constructors; decoding,
 * drawing and measuring text fail with a clear message.
 */
class GraphicsTest {
    @Test
    fun valuesWork() {
        assertEquals(30, Rect(10, 20, 40, 60).width())
        assertEquals(0xFF112233.toInt(), Color.parseColor("#112233"))
        assertEquals(0x22, Color.green(Color.rgb(0x11, 0x22, 0x33)))
    }

    @Test
    fun aPaintCanBeSetUp() {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            alpha = 0x80
            textSize = 24f
            style = Paint.Style.STROKE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        assertTrue(paint.isAntiAlias)
        assertEquals(0x80FF0000.toInt(), paint.color)
        assertEquals(24f, android.text.TextPaint(paint.flags).apply { textSize = 24f }.textSize)
        assertTrue(paint.typeface.isBold)
        val gray = ColorMatrix().also { (paint.colorFilter as ColorMatrixColorFilter).getColorMatrix(it) }
        assertEquals(0.213f, gray.array[0], 0.0001f)
        val values = FloatArray(9).also { Matrix().apply { postScale(2f, 3f); postTranslate(5f, 7f) }.getValues(it) }
        assertEquals(listOf(2f, 0f, 5f, 0f, 3f, 7f, 0f, 0f, 1f), values.toList())
        Path().apply { moveTo(0f, 0f); quadTo(1f, 1f, 2f, 0f); close() }
        assertEquals(25f, Rect(10, 20, 40, 60).exactCenterX())
        try {
            paint.measureText("text")
            fail("no fonts here")
        } catch (e: UnsupportedOperationException) {
            assertTrue(e.message!!, "not available" in e.message!!)
        }
    }

    @Test
    fun drawingFailsClearly() {
        try {
            BitmapFactory.decodeByteArray(ByteArray(4), 0, 4)
            fail("no images here")
        } catch (e: UnsupportedOperationException) {
            assertTrue(e.message!!, "not available" in e.message!!)
        }
    }
}
