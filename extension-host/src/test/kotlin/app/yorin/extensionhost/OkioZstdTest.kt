package app.yorin.extensionhost

import com.squareup.zstd.okio.zstdCompress
import com.squareup.zstd.okio.zstdDecompress
import okio.Buffer
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.decodeHex
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Extensions keep caches and read data files in Zstandard through zstd-kmp's Okio functions. */
class OkioZstdTest {
    private fun compress(text: String): Buffer {
        val out = Buffer()
        out.zstdCompress().buffer().use { it.writeUtf8(text) }
        return out
    }

    @Test
    fun whatIsWrittenReadsBack() {
        for (text in listOf("", "{\"filters\":[]}", "x".repeat(300_000) + "end")) {
            val compressed = compress(text)
            if (text.length > 1000) assertTrue(compressed.size < text.length / 10)
            assertEquals(text, compressed.zstdDecompress().buffer().use { it.readUtf8() })
        }
    }

    @Test
    fun itWritesZstandardFrames() {
        assertEquals("28b52ffd", compress("hi").readByteString().substring(0, 4).hex())
    }

    @Test
    fun theZstdToolsFramesAreRead() {
        // Made by the zstd library (level 19 and 3): compressed blocks with matches, and Huffman-coded literals
        val small = "KLUv/SAYbQAAOGhlbGxvIAoBAJlLEQ==".decodeBase64()!!
        assertEquals("hello hello hello hello\n", Buffer().write(small).zstdDecompress().buffer().readUtf8())
        val big = ("KLUv/WBiuJ0EAHLEDRKwVQc8NiyspFK5JTsly7NDVwLHFDLE/f//bdu27bZt2x5TyBB3eW0x4NhSPCGhREQ1MOC1xQIvIICjkscGtbg6VE5h" +
            "FVGOwhShHFBYo2KKwFhfzdZSn5rVor6a1bK+mqmlvjWrRX3XbE4tcuuLr2ZwanlXn9uatV8Lm/rW1aEGnsIoohyFKUI5hTFFpEp0Ag==").decodeBase64()!!
        val expected = (0 until 2000).joinToString("") { "line ${it % 37} of a cache file\n" }
        assertEquals(expected, Buffer().write(big).zstdDecompress().buffer().readUtf8())
        // A single-segment frame of one RLE block: "a" five times
        assertEquals("aaaaa", Buffer().write("28b52ffd 2005 2b0000 61".replace(" ", "").decodeHex()).zstdDecompress().buffer().readUtf8())
    }
}
