package app.yorin.server.cloudstream

import app.yorin.extensionhost.Dex2JarConverter
import java.io.File
import java.security.MessageDigest

/**
 * Converts a `.cs3` (a ZIP with `classes*.dex` and `manifest.json`) to a JVM jar with dex2jar, as Suwayomi does for
 * Mihon APKs. Jars are cached by the SHA-256 of the `.cs3`, so each file is converted once.
 */
class DexConverter(private val jarsDir: File) {

    class ConversionException(message: String) : Exception(message)

    /** The jar for [cs3], converting it when there is none yet. */
    fun jarFor(cs3: File): File {
        val bytes = cs3.readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val jar = File(jarsDir, "${cs3.nameWithoutExtension.substringBefore('-')}-${hash.take(16)}.jar")
        if (jar.isFile) return jar
        jarsDir.mkdirs()
        val tmp = File(jarsDir, jar.name + ".tmp")
        tmp.delete()
        // The extension host's converter: no zip file system (the iPhone runtime has no jdk.zipfs), and the fixes
        // that make R8-shrunk code verify and load.
        try {
            Dex2JarConverter().convert(cs3, tmp)
        } catch (e: Exception) {
            tmp.delete()
            throw ConversionException("dex2jar could not convert ${cs3.name}: ${e.message}")
        }
        if (!tmp.renameTo(jar)) throw ConversionException("cannot write ${jar.name}")
        return jar
    }
}
