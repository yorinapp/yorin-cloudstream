package app.yorin.extensionhost

import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * A demo for trying the host on a phone or the Simulator (`./gradlew :extension-host:demoSite -PdemoBind=0.0.0.0
 * -PdemoHost=<this Mac's LAN address>`): the made-up site and an extension repository holding the example extension,
 * whose default address is changed to this site's. Test code only; nothing real is involved.
 *
 * Arguments: bind address, public host, port.
 */
fun main(args: Array<String>) {
    val bind = args.getOrElse(0) { "127.0.0.1" }
    val publicHost = args.getOrElse(1) { bind }
    val port = args.getOrElse(2) { "4620" }.toInt()
    val site = FakeSite(bind, port, publicHost)
    val work = Files.createTempDirectory("demo-apk").toFile()
    val classes = File(System.getProperty("yorin.example.jar"))
    System.setProperty("yorin.example.jar", withBaseUrl(classes, EXAMPLE_DEFAULT, site.baseUrl, File(work, "example-demo.jar")).path)
    val apks = ExampleApk(work)
    val signer = apks.signer("example")
    site.putRepoFile("apk/example.apk", apks.build("example", signer))
    site.repoFiles["repo.json"] = """
        {"meta": {"name": "Example Repository", "shortName": "Example", "website": "https://example.org",
         "signingKeyFingerprint": "${signer.fingerprint}"}}
    """.trimIndent().toByteArray()
    site.repoFiles["index.min.json"] = """
        [{"name": "Tachiyomi: Example Manga", "pkg": "${ExampleApk.PACKAGE}", "apk": "example.apk", "lang": "all",
          "code": 3, "version": "1.4.3", "nsfw": 0, "sources": [
            {"id": ${ExampleExtensionTest.idOf("en")}, "lang": "en", "name": "Example Manga", "baseUrl": "https://example.org"},
            {"id": ${ExampleExtensionTest.idOf("ja")}, "lang": "ja", "name": "Example Manga", "baseUrl": "https://example.org"}]}]
    """.trimIndent().toByteArray()
    println("Demo repository: ${site.baseUrl}/repo/index.min.json")
    Thread.currentThread().join()
}

private const val EXAMPLE_DEFAULT = "http://127.0.0.1:9"

/** A copy of the example's classes with every string constant [from] replaced by [to]. */
private fun withBaseUrl(jar: File, from: String, to: String, out: File): File {
    ZipFile(jar).use { zip ->
        ZipOutputStream(out.outputStream()).use { dst ->
            for (entry in zip.entries()) {
                val bytes = zip.getInputStream(entry).readBytes()
                dst.putNextEntry(java.util.zip.ZipEntry(entry.name))
                dst.write(if (entry.name.endsWith(".class")) replaceConstant(bytes, from, to) else bytes)
                dst.closeEntry()
            }
        }
    }
    return out
}

private fun replaceConstant(bytes: ByteArray, from: String, to: String): ByteArray {
    val writer = ClassWriter(0)
    ClassReader(bytes).accept(
        object : ClassVisitor(Opcodes.ASM9, writer) {
            override fun visitField(access: Int, name: String?, descriptor: String?, signature: String?, value: Any?): FieldVisitor? =
                super.visitField(access, name, descriptor, signature, if (value == from) to else value)

            override fun visitMethod(access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?): MethodVisitor {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
                return object : MethodVisitor(Opcodes.ASM9, mv) {
                    override fun visitLdcInsn(value: Any?) = super.visitLdcInsn(if (value == from) to else value)
                }
            }
        },
        0,
    )
    return writer.toByteArray()
}
