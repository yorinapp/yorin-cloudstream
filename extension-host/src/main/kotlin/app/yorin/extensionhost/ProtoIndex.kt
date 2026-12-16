// The field numbers are Mihon's NetworkExtensionStore (@ProtoNumber), https://github.com/mihonapp/mihon
// data/src/main/java/mihon/data/extension/model/NetworkExtensionStore.kt at 2cf5477dd036; Copyright The Mihon
// Open Source Project, Apache-2.0. Table in yorinapp/yorin contracts/fixtures/extension-host/README.md.
package app.yorin.extensionhost

/**
 * Reads Mihon's protobuf store index (`index_v2`, `index.pb`) and its extension list by hand, so the host needs no
 * protobuf library (the iPhone runtime ships every jar it depends on). Absent fields take proto3 defaults, unknown
 * fields are skipped; a truncated message or a known field of the wrong wire type throws
 * [IllegalArgumentException].
 */
object ProtoIndex {

    /**
     * Whose schema: Mihon's, or Aniyomi's own index (`NetworkAnimeExtensionStore` in aniyomiorg/aniyomi,
     * Apache-2.0), which differs from Mihon's in the extension message: field 8 is `isTorrent` (a bool) and the
     * sources are field 9, and a source's message is field 6 (Mihon: 8 and 7).
     */
    enum class Family { MIHON, ANIYOMI }

    fun store(bytes: ByteArray, family: Family = Family.MIHON): NetworkExtensionStore {
        var name = ""
        var badgeLabel = ""
        var signingKey = ""
        var contact = NetworkExtensionStore.Contact("", null)
        var extensionList: NetworkExtensionStore.ExtensionList? = null
        var extensionListUrl: String? = null
        Reader(bytes).forEach { field, r ->
            when (field) {
                1 -> name = r.string()
                2 -> badgeLabel = r.string()
                3 -> signingKey = r.string()
                4 -> contact = contact(r.message())
                101 -> extensionList = extensionList(r.message(), family)
                102 -> extensionListUrl = r.string()
                else -> r.skip()
            }
        }
        return NetworkExtensionStore(name, badgeLabel, signingKey, contact, extensionList, extensionListUrl)
    }

    fun extensionList(bytes: ByteArray, family: Family = Family.MIHON): NetworkExtensionStore.ExtensionList {
        val extensions = mutableListOf<NetworkExtensionStore.Extension>()
        Reader(bytes).forEach { field, r ->
            if (field == 1) extensions += extension(r.message(), family) else r.skip()
        }
        return NetworkExtensionStore.ExtensionList(extensions)
    }

    private fun contact(bytes: ByteArray): NetworkExtensionStore.Contact {
        var website = ""
        var discord: String? = null
        Reader(bytes).forEach { field, r ->
            when (field) {
                1 -> website = r.string()
                2 -> discord = r.string()
                else -> r.skip()
            }
        }
        return NetworkExtensionStore.Contact(website, discord)
    }

    private fun extension(bytes: ByteArray, family: Family): NetworkExtensionStore.Extension {
        var name = ""
        var packageName = ""
        var resources = NetworkExtensionStore.Resources("", "")
        var extensionLib = ""
        var versionCode = 0L
        var versionName = ""
        var contentWarning = NetworkExtensionStore.ContentWarning.UNSPECIFIED
        val sources = mutableListOf<NetworkExtensionStore.Source>()
        Reader(bytes).forEach { field, r ->
            when (field) {
                1 -> name = r.string()
                2 -> packageName = r.string()
                3 -> resources = resources(r.message())
                4 -> extensionLib = r.string()
                5 -> versionCode = r.int64()
                6 -> versionName = r.string()
                7 -> contentWarning = NetworkExtensionStore.ContentWarning.entries
                    .getOrElse(r.int64().toInt()) { NetworkExtensionStore.ContentWarning.UNSPECIFIED }
                8 -> if (family == Family.MIHON) sources += source(r.message(), family) else r.skip()
                9 -> if (family == Family.ANIYOMI) sources += source(r.message(), family) else r.skip()
                else -> r.skip()
            }
        }
        return NetworkExtensionStore.Extension(
            name, packageName, resources, extensionLib, versionCode, versionName, contentWarning, sources,
        )
    }

    private fun resources(bytes: ByteArray): NetworkExtensionStore.Resources {
        var apkUrl = ""
        var iconUrl = ""
        Reader(bytes).forEach { field, r ->
            when (field) {
                1 -> apkUrl = r.string()
                2 -> iconUrl = r.string()
                else -> r.skip()
            }
        }
        return NetworkExtensionStore.Resources(apkUrl, iconUrl)
    }

    private fun source(bytes: ByteArray, family: Family): NetworkExtensionStore.Source {
        var id = 0L
        var name = ""
        var language = ""
        var homeUrl = ""
        val mirrorUrls = mutableListOf<String>()
        var message: String? = null
        val messageField = if (family == Family.MIHON) 7 else 6
        Reader(bytes).forEach { field, r ->
            when (field) {
                1 -> id = r.int64()
                2 -> name = r.string()
                3 -> language = r.string()
                4 -> homeUrl = r.string()
                5 -> mirrorUrls += r.string()
                else -> if (field == messageField) message = r.string() else r.skip()
            }
        }
        return NetworkExtensionStore.Source(id, name, language, homeUrl, mirrorUrls, message)
    }

    /** The protobuf wire format, as much as an extension index uses (and skipping the rest). */
    private class Reader(private val bytes: ByteArray) {
        private var pos = 0
        private var wire = 0

        fun forEach(block: (field: Int, reader: Reader) -> Unit) {
            while (pos < bytes.size) {
                val key = varint()
                val field = (key ushr 3).toInt()
                wire = (key and 7).toInt()
                require(field > 0) { "Bad protobuf field number" }
                block(field, this)
            }
        }

        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                require(pos < bytes.size) { "Truncated protobuf" }
                val b = bytes[pos++].toInt()
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
                require(shift < 64) { "Bad protobuf varint" }
            }
        }

        fun int64(): Long {
            require(wire == 0) { "Expected a varint protobuf field" }
            return varint()
        }

        fun message(): ByteArray {
            require(wire == 2) { "Expected a length-delimited protobuf field" }
            val length = varint()
            require(length >= 0 && length <= bytes.size - pos) { "Truncated protobuf" }
            return bytes.copyOfRange(pos, pos + length.toInt()).also { pos += length.toInt() }
        }

        fun string(): String = message().toString(Charsets.UTF_8)

        fun skip() {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> message()
                5 -> advance(4)
                else -> throw IllegalArgumentException("Unsupported protobuf wire type $wire")
            }
        }

        private fun advance(n: Int) {
            require(n <= bytes.size - pos) { "Truncated protobuf" }
            pos += n
        }
    }
}
