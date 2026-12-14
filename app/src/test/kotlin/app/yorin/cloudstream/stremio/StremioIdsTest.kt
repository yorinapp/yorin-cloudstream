package app.yorin.cloudstream.stremio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StremioIdsTest {
    @Test
    fun roundTripsUrlsAndEpisodeData() {
        for (payload in listOf("https://x.test/a?b=c&d=é", "{\"id\":1,\"q\":\"a/b\"}", "", "ü~日本語")) {
            val id = StremioIds.encode("Demo", payload)
            assertTrue(id.startsWith("cs3:Demo:"))
            assertEquals(payload, StremioIds.decode("Demo", id))
        }
    }

    @Test
    fun payloadIsUrlSafeBase64WithoutPadding() {
        val id = StremioIds.encode("Demo", "???>>>~~~")
        val payload = id.removePrefix("cs3:Demo:")
        assertTrue(payload.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertEquals("cs3:Demo:aHR0cHM6Ly9leGFtcGxlLnRlc3Q", StremioIds.encode("Demo", "https://example.test"))
    }

    @Test
    fun rejectsIdsOfOtherExtensionsAndGarbage() {
        val id = StremioIds.encode("Demo", "x")
        assertNull(StremioIds.decode("Other", id))
        assertNull(StremioIds.decode("Demo", "tt0111161"))
        assertNull(StremioIds.decode("Demo", "cs3:Demo:***"))
    }

    @Test
    fun prefixMatchesIdPrefixes() {
        assertEquals("cs3:Demo:", StremioIds.prefix("Demo"))
    }
}
