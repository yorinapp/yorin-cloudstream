package dalvik.system

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Extensions that load a bundled dex at run time get an exception they can fall back from, not a missing class. */
class DexClassLoaderTest {
    @Test
    fun loadingDexFailsClearly() {
        try {
            DexClassLoader("/data/runtime.apk", null, null, javaClass.classLoader)
            fail("no run-time dex here")
        } catch (e: UnsupportedOperationException) {
            assertTrue(e.message!!, "loads code at run time" in e.message!!)
        }
    }
}
