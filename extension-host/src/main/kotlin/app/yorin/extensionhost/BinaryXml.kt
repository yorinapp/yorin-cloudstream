package app.yorin.extensionhost

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads Android's binary XML (an APK's `AndroidManifest.xml`) into a small element tree, keeping each attribute's
 * typed value (Android's meta-data values are strings, ints, booleans or floats, and Mihon reads them by type).
 */
object BinaryXml {

    sealed interface Value {
        data class Str(val value: String) : Value
        data class IntValue(val value: Int) : Value
        data class FloatValue(val value: Float) : Value
        data class Bool(val value: Boolean) : Value
        data class Reference(val id: Int) : Value
        data class Other(val type: Int, val data: Int) : Value
    }

    class Element(val name: String, val attributes: Map<String, Value>, val children: MutableList<Element> = ArrayList()) {
        fun children(name: String): List<Element> = children.filter { it.name == name }
        fun child(name: String): Element? = children.firstOrNull { it.name == name }
        fun string(attr: String): String? = (attributes[attr] as? Value.Str)?.value
        fun int(attr: String): Int? = (attributes[attr] as? Value.IntValue)?.value
    }

    /** Android attribute names by resource id, for manifests whose attribute name strings were stripped. */
    private val ANDROID_ATTRIBUTES = mapOf(
        0x01010001 to "label",
        0x01010003 to "name",
        0x01010024 to "value",
        0x0101020c to "minSdkVersion",
        0x0101021b to "versionCode",
        0x0101021c to "versionName",
        0x01010270 to "targetSdkVersion",
    )

    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE = 0x0103
    private const val UTF8_FLAG = 1 shl 8

    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_STRING = 0x03
    private const val TYPE_FLOAT = 0x04
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_HEX = 0x11
    private const val TYPE_INT_BOOLEAN = 0x12

    /** The root element. Throws [IllegalArgumentException] when [bytes] are not binary XML. */
    fun parse(bytes: ByteArray): Element {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bytes.size >= 8 && buf.getShort(0).toInt() and 0xffff == RES_XML_TYPE) { "Not Android binary XML" }
        val fileSize = minOf(buf.getInt(4), bytes.size)
        var pos = buf.getShort(2).toInt() and 0xffff
        var strings: List<String> = emptyList()
        var resourceIds = IntArray(0)
        val stack = ArrayList<Element>()
        var root: Element? = null
        while (pos + 8 <= fileSize) {
            val type = buf.getShort(pos).toInt() and 0xffff
            val headerSize = buf.getShort(pos + 2).toInt() and 0xffff
            val size = buf.getInt(pos + 4)
            require(size >= 8 && pos + size <= fileSize) { "Bad chunk at $pos" }
            when (type) {
                RES_STRING_POOL_TYPE -> strings = stringPool(buf, pos)
                RES_XML_RESOURCE_MAP_TYPE -> resourceIds = IntArray((size - headerSize) / 4) { buf.getInt(pos + headerSize + it * 4) }
                RES_XML_START_ELEMENT_TYPE -> {
                    val ext = pos + headerSize
                    val name = strings.getOrNull(buf.getInt(ext + 4)) ?: ""
                    val attrStart = buf.getShort(ext + 8).toInt() and 0xffff
                    val attrSize = buf.getShort(ext + 10).toInt() and 0xffff
                    val attrCount = buf.getShort(ext + 12).toInt() and 0xffff
                    val attributes = LinkedHashMap<String, Value>()
                    for (i in 0 until attrCount) {
                        val a = ext + attrStart + i * attrSize
                        val nameIndex = buf.getInt(a + 4)
                        val rawIndex = buf.getInt(a + 8)
                        val dataType = buf.get(a + 15).toInt() and 0xff
                        val data = buf.getInt(a + 16)
                        val attrName = strings.getOrNull(nameIndex)?.takeIf { it.isNotEmpty() }
                            ?: resourceIds.getOrNull(nameIndex)?.let { ANDROID_ATTRIBUTES[it] }
                            ?: continue
                        attributes[attrName] = when (dataType) {
                            TYPE_STRING -> Value.Str(strings.getOrNull(data) ?: strings.getOrNull(rawIndex) ?: "")
                            TYPE_FLOAT -> Value.FloatValue(java.lang.Float.intBitsToFloat(data))
                            TYPE_INT_DEC, TYPE_INT_HEX -> Value.IntValue(data)
                            TYPE_INT_BOOLEAN -> Value.Bool(data != 0)
                            TYPE_REFERENCE -> Value.Reference(data)
                            else -> strings.getOrNull(rawIndex)?.let { Value.Str(it) } ?: Value.Other(dataType, data)
                        }
                    }
                    val element = Element(name, attributes)
                    if (stack.isEmpty()) root = root ?: element else stack.last().children += element
                    stack += element
                }
                RES_XML_END_ELEMENT_TYPE -> if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
            }
            pos += size
        }
        return root ?: throw IllegalArgumentException("Binary XML without elements")
    }

    private fun stringPool(buf: ByteBuffer, start: Int): List<String> {
        val count = buf.getInt(start + 8)
        val flags = buf.getInt(start + 16)
        val stringsStart = start + buf.getInt(start + 20)
        val headerSize = buf.getShort(start + 2).toInt() and 0xffff
        val utf8 = flags and UTF8_FLAG != 0
        return List(count) { i ->
            var p = stringsStart + buf.getInt(start + headerSize + i * 4)
            if (utf8) {
                // UTF-16 length, then UTF-8 length, each one or two bytes.
                p += if (buf.get(p).toInt() and 0x80 != 0) 2 else 1
                var len = buf.get(p).toInt() and 0xff
                if (len and 0x80 != 0) {
                    len = ((len and 0x7f) shl 8) or (buf.get(p + 1).toInt() and 0xff)
                    p += 2
                } else {
                    p += 1
                }
                val bytes = ByteArray(len)
                for (k in 0 until len) bytes[k] = buf.get(p + k)
                String(bytes, Charsets.UTF_8)
            } else {
                var len = buf.getShort(p).toInt() and 0xffff
                if (len and 0x8000 != 0) {
                    len = ((len and 0x7fff) shl 16) or (buf.getShort(p + 2).toInt() and 0xffff)
                    p += 4
                } else {
                    p += 2
                }
                val chars = CharArray(len) { k -> buf.getChar(p + k * 2) }
                String(chars)
            }
        }
    }
}
