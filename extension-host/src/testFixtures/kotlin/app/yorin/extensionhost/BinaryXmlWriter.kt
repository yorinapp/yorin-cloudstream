package app.yorin.extensionhost

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes Android binary XML, enough for a test APK's manifest (what aapt2 would compile). */
object BinaryXmlWriter {

    const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    sealed interface Value {
        data class Str(val value: String) : Value
        data class IntValue(val value: Int) : Value
        data class FloatValue(val value: Float) : Value
        data class Bool(val value: Boolean) : Value
    }

    /** [attributes] by name; android: attributes are written in the android namespace with their resource ids. */
    class Node(val name: String, val attributes: List<Pair<String, Value>>, val children: List<Node> = emptyList())

    private val ANDROID_IDS = mapOf(
        "label" to 0x01010001,
        "name" to 0x01010003,
        "value" to 0x01010024,
        "minSdkVersion" to 0x0101020c,
        "versionCode" to 0x0101021b,
        "versionName" to 0x0101021c,
    )

    fun write(root: Node): ByteArray {
        // Attribute names with resource ids first, so the resource map lines up with the string pool.
        val strings = ArrayList<String>()
        fun index(s: String): Int = strings.indexOf(s).takeIf { it >= 0 } ?: strings.size.also { strings += s }
        val idNames = ANDROID_IDS.keys.toList()
        idNames.forEach(::index)
        fun collect(n: Node) {
            index(n.name)
            n.attributes.forEach { (k, v) -> index(k); if (v is Value.Str) index(v.value) }
            n.children.forEach(::collect)
        }
        collect(root)
        index("android")
        index(ANDROID_NS)

        val body = ByteArrayOutputStream()
        body.write(stringPool(strings))
        body.write(chunk(0x0180, 8, idNames.flatMap { le(ANDROID_IDS.getValue(it)) }.toByteArray()))
        body.write(chunk(0x0100, 16, ints(1, -1, index("android"), index(ANDROID_NS))))
        fun element(n: Node) {
            val attrs = ByteArrayOutputStream()
            for ((name, value) in n.attributes) {
                val ns = if (name in ANDROID_IDS || name in setOf("versionCode", "versionName")) index(ANDROID_NS) else -1
                val (type, data, raw) = when (value) {
                    is Value.Str -> Triple(0x03, index(value.value), index(value.value))
                    is Value.IntValue -> Triple(0x10, value.value, -1)
                    is Value.FloatValue -> Triple(0x04, java.lang.Float.floatToIntBits(value.value), -1)
                    is Value.Bool -> Triple(0x12, if (value.value) -1 else 0, -1)
                }
                attrs.write(ints(ns, index(name), raw))
                attrs.write(byteArrayOf(8, 0, 0, type.toByte()))
                attrs.write(ints(data))
            }
            val ext = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(-1).putInt(index(n.name)).putShort(20).putShort(20)
                .putShort(n.attributes.size.toShort()).putShort(0).putShort(0).putShort(0).array()
            body.write(chunk(0x0102, 16, ints(1, -1) + ext + attrs.toByteArray()))
            n.children.forEach(::element)
            body.write(chunk(0x0103, 16, ints(1, -1, -1, index(n.name))))
        }
        element(root)
        body.write(chunk(0x0101, 16, ints(1, -1, index("android"), index(ANDROID_NS))))
        return chunk(0x0003, 8, body.toByteArray())
    }

    private fun stringPool(strings: List<String>): ByteArray {
        val data = ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        for (s in strings) {
            offsets += data.size()
            data.write(le16(s.length))
            s.forEach { data.write(le16(it.code)) }
            data.write(le16(0))
        }
        while (data.size() % 4 != 0) data.write(0)
        val header = ints(strings.size, 0, 0, 28 + 4 * strings.size, 0)
        return chunk(0x0001, 28, header + ints(*offsets.toIntArray()) + data.toByteArray())
    }

    /** A chunk: type, header size, total size, then [rest] (the header's remaining fields and the body). */
    private fun chunk(type: Int, headerSize: Int, rest: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + rest.size).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(type.toShort()).putShort(headerSize.toShort()).putInt(8 + rest.size).put(rest).array()

    private fun ints(vararg values: Int): ByteArray {
        val b = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        values.forEach { b.putInt(it) }
        return b.array()
    }

    private fun le(v: Int) = ints(v).toList()
    private fun le16(v: Int) = byteArrayOf((v and 0xff).toByte(), (v shr 8 and 0xff).toByte())
}
