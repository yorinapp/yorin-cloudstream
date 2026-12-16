package app.yorin.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ParentWatchTest {
    @Test
    fun parentPidComesFromTheFlagOrTheEnvironment() {
        assertNull(ServerConfig.parse(emptyArray(), emptyMap()).parentPid)
        assertEquals(42L, ServerConfig.parse(emptyArray(), mapOf("YORIN_SERVER_PARENT_PID" to "42")).parentPid)
        assertEquals(7L, ServerConfig.parse(arrayOf("--parent-pid", "7"), mapOf("YORIN_SERVER_PARENT_PID" to "42")).parentPid)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aBadParentPidIsRefused() {
        ServerConfig.parse(arrayOf("--parent-pid", "abc"), emptyMap())
    }

    @Test
    fun aLiveProcessIsNotGone() {
        assertFalse(ParentWatch.isGone(ProcessHandle.current().pid()))
    }

    @Test
    fun aMissingProcessIsGone() {
        assertTrue(ParentWatch.isGone(Long.MAX_VALUE / 2))
    }

    @Test
    fun theWatchFiresWhenTheParentExits() {
        val parent = ProcessBuilder("sleep", "30").start()
        val gone = CountDownLatch(1)
        ParentWatch.start(parent.pid(), periodMillis = 50) { gone.countDown() }
        assertFalse(gone.await(300, TimeUnit.MILLISECONDS))
        parent.destroyForcibly().waitFor()
        assertTrue(gone.await(5, TimeUnit.SECONDS))
    }
}
