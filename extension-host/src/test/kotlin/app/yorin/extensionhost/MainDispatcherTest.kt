package app.yorin.extensionhost

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Extensions switch to Dispatchers.Main (to set a WebView up, as Android wants); it is the Handler's thread here. */
class MainDispatcherTest {
    @Test
    fun mainIsTheHandlersThread() = runBlocking {
        val caller = Thread.currentThread().name
        val main = withContext(Dispatchers.Main) {
            val outer = Thread.currentThread().name
            assertEquals(outer, withContext(Dispatchers.Main.immediate) { Thread.currentThread().name })
            outer
        }
        assertTrue(main, main.startsWith("android-main")) // the test run names coroutines after the thread
        assertNotEquals(caller, main)
    }
}
