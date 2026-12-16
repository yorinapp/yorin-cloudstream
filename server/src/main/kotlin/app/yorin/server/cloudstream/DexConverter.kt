package app.yorin.server.cloudstream

import com.googlecode.d2j.Method
import com.googlecode.d2j.dex.Dex2jar
import com.googlecode.d2j.dex.DexExceptionHandler
import com.googlecode.d2j.node.DexMethodNode
import org.objectweb.asm.MethodVisitor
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
        val errors = ArrayList<String>()
        val handler = object : DexExceptionHandler {
            override fun handleFileException(e: Exception) {
                errors += "file: ${e.message}"
            }

            override fun handleMethodTranslateException(method: Method, node: DexMethodNode, mv: MethodVisitor, e: Exception) {
                errors += "${method.owner}.${method.name}: ${e.message}"
            }
        }
        Dex2jar.from(bytes)
            .withExceptionHandler(handler)
            .reUseReg(false)
            .topoLogicalSort()
            .skipDebug(false)
            .optimizeSynchronized(true)
            .printIR(false)
            .noCode(false)
            .skipExceptions(false)
            .dontSanitizeNames(true)
            .to(tmp.toPath())
        if (errors.isNotEmpty()) {
            tmp.delete()
            throw ConversionException("dex2jar could not convert ${cs3.name}: ${errors.take(3).joinToString("; ")}")
        }
        if (!tmp.renameTo(jar)) throw ConversionException("cannot write ${jar.name}")
        return jar
    }
}
