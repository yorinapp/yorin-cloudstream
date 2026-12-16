package android.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Android's LruCache behaviour, which extensions use for their own caches. */
class LruCacheTest {
    @Test
    fun evictsTheLeastRecentlyUsed() {
        val evicted = ArrayList<String>()
        val cache = object : LruCache<String, String>(2) {
            override fun entryRemoved(evicted0: Boolean, key: String, oldValue: String, newValue: String?) {
                if (evicted0) evicted += key
            }
        }
        cache.put("a", "1")
        cache.put("b", "2")
        assertEquals("1", cache.get("a"))
        cache.put("c", "3")
        assertEquals(listOf("b"), evicted)
        assertNull(cache.get("b"))
        assertEquals(listOf("a", "c"), cache.snapshot().keys.toList())
        assertEquals(1, cache.hitCount())
        assertEquals(1, cache.missCount())
    }

    @Test
    fun sizeOfAndCreate() {
        val cache = object : LruCache<String, String>(5) {
            override fun sizeOf(key: String, value: String) = value.length
            override fun create(key: String) = key.uppercase()
        }
        assertEquals("ABC", cache.get("abc"))
        assertEquals(3, cache.size())
        cache.put("x", "xyz")
        assertEquals(3, cache.size())
        assertNull(cache.snapshot()["abc"])
        cache.evictAll()
        assertEquals(0, cache.size())
    }
}
