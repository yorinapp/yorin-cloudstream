package app.yorin.extensionhost

import app.yorin.extensionhost.BinaryXmlWriter.Node
import app.yorin.extensionhost.BinaryXmlWriter.Value
import com.android.apksig.ApkSigner
import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.DirectoryClassFileProvider
import com.android.tools.r8.JdkClassFileProvider
import com.android.tools.r8.OutputMode
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Builds an example extension (src/example, Mihon; src/exampleAnime, Aniyomi) into an APK the way an extension's
 * build does: D8 turns its classes ([jar]) into `classes.dex`, the manifest is written as binary XML with the
 * family's feature and metadata, and apksig signs it (v1 and v2) with a key made for the test run by keytool. Nothing
 * is downloaded or taken from a real extension. [classpath] is what the classes link against (the host's API).
 */
class ExampleApk(
    private val workDir: File,
    private val jar: File = File(System.getProperty("yorin.example.jar")),
    private val classpath: List<File> = (System.getProperty("yorin.example.classpath") ?: System.getProperty("java.class.path"))
        .split(File.pathSeparator).map(::File),
) {

    class Signer(val key: PrivateKey, val certificate: X509Certificate) {
        val fingerprint: String get() = ApkSignatures.sha256(certificate.encoded)
    }

    private val dex: File by lazy { buildDex() }

    fun signer(alias: String): Signer {
        val store = File(workDir, "$alias.p12")
        if (!store.isFile) {
            val keytool = File(System.getProperty("java.home"), "bin/keytool").path
            val process = ProcessBuilder(
                keytool, "-genkeypair", "-keystore", store.path, "-storetype", "PKCS12", "-alias", alias,
                "-keyalg", "RSA", "-keysize", "2048", "-validity", "3650", "-dname", "CN=Yorin Example ($alias)",
                "-storepass", PASSWORD, "-keypass", PASSWORD,
            ).redirectErrorStream(true).start()
            val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
            check(process.waitFor() == 0) { "keytool failed: $output" }
        }
        val ks = KeyStore.getInstance("PKCS12").apply { store.inputStream().use { load(it, PASSWORD.toCharArray()) } }
        return Signer(ks.getKey(alias, PASSWORD.toCharArray()) as PrivateKey, ks.getCertificate(alias) as X509Certificate)
    }

    /**
     * The example APK; [signer] null leaves it unsigned. An Aniyomi APK ([family] ANIME) declares its lib as an
     * integer, as Aniyomi reads it, and only when [extensionLib] is given.
     */
    fun build(
        name: String,
        signer: Signer?,
        versionCode: Int = 3,
        versionName: String = "1.4.3",
        extensionLib: Float? = 1.4f,
        nsfw: Int = 0,
        sourceClass: String = ".ExampleFactory",
        family: ExtensionFamily = ExtensionFamily.MANGA,
        packageName: String = PACKAGE,
        label: String = "Example Manga",
    ): File {
        val keys = ApkInfo.Keys.of(family)
        val metaData = buildList {
            add(meta(keys.sourceClass, Value.Str(sourceClass)))
            add(meta(keys.nsfw, Value.IntValue(nsfw)))
            extensionLib?.let {
                add(meta(keys.extensionLib, if (family == ExtensionFamily.ANIME) Value.IntValue(it.toInt()) else Value.FloatValue(it)))
            }
        }
        val manifest = Node(
            "manifest",
            listOf(
                "package" to Value.Str(packageName),
                "versionCode" to Value.IntValue(versionCode),
                "versionName" to Value.Str(versionName),
            ),
            listOf(
                Node("uses-sdk", listOf("minSdkVersion" to Value.IntValue(MIN_SDK))),
                Node("uses-feature", listOf("name" to Value.Str(keys.feature))),
                Node("application", listOf("label" to Value.Str(keys.labelPrefix + label)), metaData),
            ),
        )
        val unsigned = File(workDir, "$name-unsigned.apk")
        ZipOutputStream(unsigned.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(BinaryXmlWriter.write(manifest))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(dex.readBytes())
            zip.closeEntry()
        }
        if (signer == null) return unsigned
        val signed = File(workDir, "$name.apk")
        ApkSigner.Builder(listOf(ApkSigner.SignerConfig.Builder("example", signer.key, listOf(signer.certificate)).build()))
            .setInputApk(unsigned)
            .setOutputApk(signed)
            .setMinSdkVersion(MIN_SDK)
            .build()
            .sign()
        return signed
    }

    private fun meta(name: String, value: Value) = Node("meta-data", listOf("name" to Value.Str(name), "value" to value))

    private fun buildDex(): File {
        val out = File(workDir, "dex").apply { mkdirs() }
        val builder = D8Command.builder()
            .addProgramFiles(jar.toPath())
            .addLibraryResourceProvider(JdkClassFileProvider.fromSystemJdk())
            .setMinApiLevel(MIN_SDK)
            .setMode(CompilationMode.RELEASE)
            .setOutput(out.toPath(), OutputMode.DexIndexed)
        classpath.filter { it.exists() && it != jar }.forEach {
            if (it.isDirectory) {
                builder.addClasspathResourceProvider(DirectoryClassFileProvider.fromDirectory(it.toPath()))
            } else {
                builder.addClasspathFiles(it.toPath())
            }
        }
        D8.run(builder.build())
        return File(out, "classes.dex").also { check(Files.size(it.toPath()) > 0) }
    }

    companion object {
        const val PACKAGE = "app.yorin.example.mihon"
        const val ANIME_PACKAGE = "app.yorin.example.aniyomi"
        /**
         * API 21, as real extensions are built: D8 writes a dex 035, which dex2jar turns into Java 6 (version 50)
         * classes. At API 24 the dex is 037 and the classes Java 8 (52), and Suwayomi-Server (v2.4.2373) refused the
         * example with a VerifyError: its BytecodeEditor swaps java.text.SimpleDateFormat for its own class in the
         * code but not in the stack map frames dex2jar computed, and only Java 6 classes may fall back to the old
         * verifier, which ignores frames. (API 24 also lets D8 reuse argument registers, which puts a
         * SimpleDateFormat in more frames.) The examples call no interface default with invoke-super, which Java 6
         * classes can't express; see their getSourcePreferences().
         */
        const val MIN_SDK = 21
        private const val PASSWORD = "example"
    }
}
