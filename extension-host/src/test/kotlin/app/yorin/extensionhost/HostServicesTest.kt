package app.yorin.extensionhost

import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.nio.file.Files
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Extensions look up the app's services with Injekt, in static initializers: each one Mihon's apps register. */
class HostServicesTest {
    @Test
    fun theAppsServicesAreRegistered() {
        ExtensionHost(Files.createTempDirectory("host").toFile(), OkHttpHostHttp())
        Injekt.get<NetworkHelper>()
        Injekt.get<Json>()
        assertSame(ProtoBuf, Injekt.get<ProtoBuf>())
        assertEquals(4, runBlocking { Injekt.get<JavaScriptEngine>().evaluate<Int>("2 * 2") })
    }

    /** Android's ciphers that the JDK lacks: extensions decrypt with them. */
    @Test
    fun androidsCiphersAreThere() {
        ExtensionHost(Files.createTempDirectory("host").toFile(), OkHttpHostHttp())
        val key = SecretKeySpec(ByteArray(16) { it.toByte() }, "AES")
        val iv = IvParameterSpec(ByteArray(16))
        fun run(transformation: String, mode: Int, data: ByteArray) =
            Cipher.getInstance(transformation).apply { init(mode, key, iv) }.doFinal(data)
        val text = "seventeen bytes!!".toByteArray()
        val pkcs7 = run("AES/CBC/PKCS7Padding", Cipher.ENCRYPT_MODE, text)
        assertArrayEquals(run("AES/CBC/PKCS5Padding", Cipher.ENCRYPT_MODE, text), pkcs7)
        assertArrayEquals(text, run("AES/CBC/PKCS7PADDING", Cipher.DECRYPT_MODE, pkcs7))
        val zero = run("AES/CBC/ZEROBYTEPADDING", Cipher.ENCRYPT_MODE, text)
        assertEquals(32, zero.size)
        assertArrayEquals(text, run("AES/CBC/ZeroBytePadding", Cipher.DECRYPT_MODE, zero))
        // The JDK's own provider still answers what it has
        assertEquals("SunJCE", Cipher.getInstance("AES/CBC/PKCS5Padding").provider.name)
    }
}
