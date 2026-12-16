package app.yorin.server.android

import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * [SharedPreferences] kept in memory and written to one JSON file on every apply/commit (atomically, through a
 * temporary file). Values keep their type: `{"k": {"t": "int", "v": 3}}`.
 */
class JsonSharedPreferences(private val file: File) : SharedPreferences {
    private val values = LinkedHashMap<String, Any>()
    private val listeners = CopyOnWriteArrayList<SharedPreferences.OnSharedPreferenceChangeListener>()

    init {
        if (file.isFile) runCatching { read() }
    }

    private fun read() {
        val root = Json.parseToJsonElement(file.readText()) as? JsonObject ?: return
        for ((key, node) in root) {
            val obj = node as? JsonObject ?: continue
            val v = obj["v"] ?: continue
            values[key] = when ((obj["t"] as? JsonPrimitive)?.content) {
                "int" -> v.jsonPrimitive.int
                "long" -> v.jsonPrimitive.long
                "float" -> v.jsonPrimitive.double.toFloat()
                "boolean" -> v.jsonPrimitive.boolean
                "set" -> (v as JsonArray).map { it.jsonPrimitive.content }.toSet()
                else -> v.jsonPrimitive.content
            }
        }
    }

    @Synchronized
    private fun write() {
        val root = buildJsonObject {
            for ((key, value) in values) {
                put(key, buildJsonObject {
                    when (value) {
                        is Int -> { put("t", "int"); put("v", value) }
                        is Long -> { put("t", "long"); put("v", value) }
                        is Float -> { put("t", "float"); put("v", value) }
                        is Boolean -> { put("t", "boolean"); put("v", value) }
                        is Set<*> -> { put("t", "set"); putJsonArray("v") { value.forEach { add(JsonPrimitive(it.toString())) } } }
                        else -> { put("t", "string"); put("v", value.toString()) }
                    }
                })
            }
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    @Synchronized override fun getAll(): Map<String, *> = HashMap(values)
    @Synchronized override fun getString(key: String, defValue: String?): String? = values[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    @Synchronized override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? = values[key] as? Set<String> ?: defValues
    @Synchronized override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
    @Synchronized override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
    @Synchronized override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
    @Synchronized override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
    @Synchronized override fun contains(key: String): Boolean = values.containsKey(key)

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        listeners += listener
    }

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        listeners -= listener
    }

    override fun edit(): SharedPreferences.Editor = EditorImpl()

    private inner class EditorImpl : SharedPreferences.Editor {
        private val changes = LinkedHashMap<String, Any?>()
        private var clear = false

        override fun putString(key: String, value: String?) = apply { changes[key] = value }
        override fun putStringSet(key: String, values: Set<String>?) = apply { changes[key] = values?.toSet() }
        override fun putInt(key: String, value: Int) = apply { changes[key] = value }
        override fun putLong(key: String, value: Long) = apply { changes[key] = value }
        override fun putFloat(key: String, value: Float) = apply { changes[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { changes[key] = value }
        override fun remove(key: String) = apply { changes[key] = null }
        override fun clear() = apply { clear = true }

        override fun commit(): Boolean {
            val changed: List<String>
            synchronized(this@JsonSharedPreferences) {
                if (clear) values.clear()
                for ((key, value) in changes) if (value == null) values.remove(key) else values[key] = value
                changed = changes.keys.toList()
                write()
            }
            for (key in changed) listeners.forEach { it.onSharedPreferenceChanged(this@JsonSharedPreferences, key) }
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
