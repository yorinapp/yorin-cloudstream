package app.yorin.extensionhost

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Aniyomi's own `index_v2` schema, and the fall back to a legacy repository's JSON list. Synthetic data only. */
class AniyomiIndexTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun varint(value: Long): ByteArray {
        val out = ByteArrayOutputStream()
        var v = value
        while (v >= 0x80) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
        return out.toByteArray()
    }

    private fun str(field: Int, text: String) = bytes(field, text.toByteArray())
    private fun bytes(field: Int, data: ByteArray) = varint(((field shl 3) or 2).toLong()) + varint(data.size.toLong()) + data
    private fun num(field: Int, value: Long) = varint((field shl 3).toLong()) + varint(value)

    /** `NetworkAnimeExtensionStore` as aniyomiorg/aniyomi numbers it. */
    private fun aniyomiIndex(): ByteArray {
        val source = num(1, 77) + str(2, "Example Anime") + str(3, "en") + str(4, "https://anime.example.test") +
            str(6, "a message")
        val extension = str(1, "Example Anime") + str(2, "example.anime.pkg") +
            bytes(3, str(1, "https://repo.example.test/a.apk") + str(2, "https://repo.example.test/a.png")) +
            str(4, "16") + num(5, 3) + str(6, "16.3") + num(7, 1) + num(8, 0) + bytes(9, source)
        val store = str(1, "Example Aniyomi repo") + str(2, "Example") + str(3, "abc123") +
            bytes(4, str(1, "https://repo.example.test")) + bytes(101, bytes(1, extension))
        return store
    }

    private fun answer(body: ByteArray) = RepoRedirects.Answer(200, null, body)

    @Test
    fun readsAniyomiProtobufIndex() {
        val files = mapOf(
            "https://repo.example.test/index.pb" to aniyomiIndex(),
        )
        val (store, extensions) = ExtensionIndex.resolve(json, "https://repo.example.test/index.pb") { answer(files.getValue(it)) }
        assertEquals("Example Aniyomi repo", store.name)
        val extension = extensions.single()
        assertEquals("example.anime.pkg", extension.pkgName)
        assertEquals(16.0, extension.libVersion, 0.0)
        val source = extension.sources.single()
        assertEquals(77L, source.id)
        assertEquals("https://anime.example.test", source.baseUrl)
    }

    @Test
    fun fallsBackToTheJsonListWhenIndexV2CannotBeRead() {
        val files = mapOf(
            "https://repo.example.test/repo.json" to
                """{"index_v2":"https://repo.example.test/index.pb","meta":{"name":"Legacy","shortName":"L","website":"https://repo.example.test","signingKeyFingerprint":"ff00"}}""".toByteArray(),
            // Not a protobuf message of either schema.
            "https://repo.example.test/index.pb" to byteArrayOf(0x0A, 0x7F, 0x01),
            "https://repo.example.test/index.min.json" to
                """[{"name":"Aniyomi: Example","pkg":"example.pkg","apk":"x.apk","lang":"en","code":2,"version":"16.2","nsfw":0,"sources":[{"id":5,"lang":"en","name":"Example","baseUrl":"https://s.example.test"}]}]""".toByteArray(),
        )
        val (store, extensions) = ExtensionIndex.resolve(json, "https://repo.example.test/repo.json") { answer(files.getValue(it)) }
        assertTrue(store.isLegacy)
        assertEquals("Example", extensions.single().name)
        assertEquals("https://repo.example.test/apk/x.apk", extensions.single().apkUrl)
    }
}
