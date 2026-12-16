package app.yorin.server.suwayomi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class SuwayomiEngineTest {
    private val payload = "not really a jar".toByteArray()
    private val payloadHash = SuwayomiEngine.sha256(payload.inputStream())
    private fun release(hash: String) = SuwayomiRelease("v0", "https://example.invalid/Suwayomi-Server-v0.jar", hash, payload.size.toLong())

    private fun dir(): File = Files.createTempDirectory("suwayomi-test").toFile()

    @Test
    fun downloadsOnceAndKeepsAVerifiedJar() {
        var downloads = 0
        val dir = dir()
        val engine = SuwayomiEngine(dir, release(payloadHash), download = { _, dest -> downloads++; dest.writeBytes(payload) })
        val jar = engine.ensureJar()
        assertEquals("Suwayomi-Server-v0.jar", jar.name)
        assertTrue(jar.isFile)
        engine.ensureJar()
        assertEquals(1, downloads)
        assertFalse(File(dir, "Suwayomi-Server-v0.jar.part").exists())
        dir.deleteRecursively()
    }

    @Test
    fun aWrongChecksumIsNeverKept() {
        val dir = dir()
        val engine = SuwayomiEngine(dir, release("0".repeat(64)), download = { _, dest -> dest.writeBytes(payload) })
        try {
            engine.ensureJar()
            fail("expected a checksum error")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("checksum"))
        }
        assertEquals(emptyList<String>(), dir.list()!!.toList())
        dir.deleteRecursively()
    }

    @Test
    fun aTamperedJarIsDownloadedAgain() {
        val dir = dir()
        File(dir, "Suwayomi-Server-v0.jar").writeText("tampered")
        var downloads = 0
        SuwayomiEngine(dir, release(payloadHash), download = { _, dest -> downloads++; dest.writeBytes(payload) }).ensureJar()
        assertEquals(1, downloads)
        dir.deleteRecursively()
    }

    @Test
    fun startFailsWithTheReasonWhenTheDownloadFails() {
        val engine = SuwayomiEngine(dir(), release(payloadHash), download = { _, _ -> throw IOException("offline") })
        engine.start()
        assertEquals(SuwayomiEngine.Status.FAILED, engine.status)
        assertEquals("offline", engine.error)
        assertEquals(null, engine.upstream())
    }

    @Test
    fun statusReportsDownloadProgress() {
        val dir = dir()
        lateinit var engine: SuwayomiEngine
        var seen: Map<String, Any?> = emptyMap()
        engine = SuwayomiEngine(dir, release(payloadHash), download = { _, dest ->
            dest.writeBytes(payload.copyOf(5))
            seen = engine.info()
            dest.writeBytes(payload)
        })
        engine.ensureJar()
        assertEquals("downloading", seen["status"])
        assertEquals(5L, seen["downloadedBytes"])
        assertEquals(payload.size.toLong(), seen["downloadBytes"])
        assertFalse("downloadedBytes" in engine.info())
        dir.deleteRecursively()
    }

    @Test
    fun aLocalJarIsUsedWithoutDownloading() {
        val dir = dir()
        val local = File(dir(), "any-name.jar").apply { writeBytes(payload) }
        val engine = SuwayomiEngine(dir, release(payloadHash), localJar = local, download = { _, _ -> fail("no download") })
        assertEquals(local, engine.ensureJar())
        assertEquals(emptyList<String>(), dir.list()!!.toList())
        dir.deleteRecursively()
        local.parentFile.deleteRecursively()
    }

    @Test
    fun aLocalJarMustBeThePinnedRelease() {
        val local = File(dir(), "other.jar").apply { writeText("another build") }
        val engine = SuwayomiEngine(dir(), release(payloadHash), localJar = local, download = { _, _ -> fail("no download") })
        engine.start()
        assertEquals(SuwayomiEngine.Status.FAILED, engine.status)
        assertTrue(engine.error!!.contains("is not Suwayomi-Server v0"))
        val missing = SuwayomiEngine(dir(), release(payloadHash), localJar = File("/nonexistent/s.jar"))
        missing.start()
        assertTrue(missing.error!!.contains("not found"))
    }

    @Test
    fun commandIsHeadlessAndLoopbackOnly() {
        val cmd = SuwayomiEngine(dir(), javaBin = "java").command(File("/x/s.jar"), 5000)
        assertTrue("-Dsuwayomi.tachidesk.config.server.ip=127.0.0.1" in cmd)
        assertTrue("-Dsuwayomi.tachidesk.config.server.port=5000" in cmd)
        assertTrue("-Dsuwayomi.tachidesk.config.server.initialOpenInBrowserEnabled=false" in cmd)
        assertTrue("-Dsuwayomi.tachidesk.config.server.systemTrayEnabled=false" in cmd)
        assertEquals(listOf("-jar", "/x/s.jar"), cmd.takeLast(2))
    }

    @Test
    fun pinnedReleaseIsTheOfficialJar() {
        val pinned = SuwayomiRelease.PINNED
        assertTrue(pinned.url.startsWith("https://github.com/Suwayomi/Suwayomi-Server/releases/download/"))
        assertEquals(64, pinned.sha256.length)
    }
}
