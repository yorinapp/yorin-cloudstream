package app.yorin.cloudstream.stremio

import java.util.LinkedHashMap

/** A small thread-safe cache whose entries expire after [ttlMs] and whose size is bounded. */
class TtlCache<K : Any, V : Any>(
    private val clock: () -> Long,
    private val ttlMs: Long,
    private val maxEntries: Int = 64,
) {
    private class Entry<V>(val value: V, val at: Long)

    private val map = object : LinkedHashMap<K, Entry<V>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?) = size > maxEntries
    }

    @Synchronized
    operator fun get(key: K): V? {
        val entry = map[key] ?: return null
        if (clock() - entry.at > ttlMs) {
            map.remove(key)
            return null
        }
        return entry.value
    }

    @Synchronized
    operator fun set(key: K, value: V) {
        map[key] = Entry(value, clock())
    }
}
