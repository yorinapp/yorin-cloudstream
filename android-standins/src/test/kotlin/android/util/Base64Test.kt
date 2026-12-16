package android.util

import org.junit.Assert.assertEquals
import org.junit.Test

class Base64Test {
    @Test
    fun flagsMatchAndroid() {
        val bytes = "hello?>".toByteArray()
        assertEquals("aGVsbG8/Pg==\n", Base64.encodeToString(bytes, Base64.DEFAULT))
        assertEquals("aGVsbG8/Pg==", Base64.encodeToString(bytes, Base64.NO_WRAP))
        assertEquals("aGVsbG8_Pg", Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
        val long = Base64.encodeToString(ByteArray(60), Base64.DEFAULT)
        assertEquals(listOf(76, 4), long.trimEnd('\n').split('\n').map { it.length })
    }

    @Test
    fun decodeIsLenient() {
        assertEquals("hello?>", String(Base64.decode("aGVsbG8_Pg", Base64.URL_SAFE)))
        assertEquals("hello?>", String(Base64.decode("aGVs\nbG8/Pg==", Base64.DEFAULT)))
    }
}
