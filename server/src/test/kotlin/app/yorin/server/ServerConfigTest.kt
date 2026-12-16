package app.yorin.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ServerConfigTest {
    @Test
    fun defaultsAreLoopbackOn4610() {
        val c = ServerConfig.parse(emptyArray())
        assertEquals("127.0.0.1", c.host)
        assertEquals(4610, c.port)
        assertEquals(setOf("cloudstream", "mihon"), c.engines)
    }

    @Test
    fun argumentsOverride() {
        val c = ServerConfig.parse(arrayOf("--port", "5000", "--engines", "cloudstream,suwayomi", "--data", "/tmp/x"))
        assertEquals(5000, c.port)
        assertEquals(setOf("cloudstream", "suwayomi"), c.engines)
        assertEquals(File("/tmp/x"), c.dataDir)
    }

    @Test
    fun mdnsIsOnUnlessTurnedOffAndALocalSuwayomiJarCanBeGiven() {
        assertTrue(ServerConfig.parse(emptyArray()).mdns)
        val c = ServerConfig.parse(arrayOf("--no-mdns", "--suwayomi-jar", "/opt/suwayomi/s.jar", "--host", "0.0.0.0"))
        assertEquals(false, c.mdns)
        assertEquals(File("/opt/suwayomi/s.jar"), c.suwayomiJar)
        assertEquals("0.0.0.0", c.host)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aBadPortIsRefused() {
        ServerConfig.parse(arrayOf("--port", "70000"))
    }

    @Test
    fun tokenIsKeptUntilReset() {
        val dir = Files.createTempDirectory("identity").toFile()
        val file = File(dir, "server.json")
        val first = ServerIdentity.loadOrCreate(file)
        assertEquals(43, first.token.length)
        assertTrue(first.token.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertEquals(first, ServerIdentity.loadOrCreate(file))
        val reset = ServerIdentity.loadOrCreate(file, resetToken = true)
        assertEquals(first.serverId, reset.serverId)
        assertNotEquals(first.token, reset.token)
        dir.deleteRecursively()
    }
}
