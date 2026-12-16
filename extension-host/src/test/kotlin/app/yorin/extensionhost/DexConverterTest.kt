package app.yorin.extensionhost

import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.JdkClassFileProvider
import com.android.tools.r8.OutputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes.*
import java.io.File
import java.net.URLClassLoader
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * What R8 does to an extension's constructors, and what the jar must keep of the APK. R8 removes a constructor that
 * only calls its superclass's and calls the nearest constructor left instead, which dex allows and the JVM does not:
 * - `new-instance Lp0;` with `invoke-direct Ljava/lang/Object;-><init>()V` (p0 has no constructor at all); dex2jar
 *   made that `new java/lang/Object`, so the JVM refused the method using it ("Type 'java/lang/Object' (current frame,
 *   stack[3]) is not assignable to 'c0'", seen in a real extension's OkHttp client setup);
 * - `new-instance Ln0;` with the arguments going to its superclass's `a0.<init>(String)`, also with a loop between the
 *   two (the register then reaches the constructor through a phi);
 * - a constructor `m0.<init>` whose super call skips a class (`m0 extends n0 extends a0`, calling `a0.<init>`): "Bad
 *   <init> method call".
 * The classes are loaded as version 51, so HotSpot verifies them by their stack map frames, without the fallback.
 */
class DexConverterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun cls(name: String, superName: String = "java/lang/Object", body: ClassWriter.() -> Unit = {}): Pair<String, ByteArray> {
        val w = object : ClassWriter(COMPUTE_FRAMES or COMPUTE_MAXS) {
            override fun getCommonSuperClass(type1: String, type2: String) = "java/lang/Object"
        }
        w.visit(V1_8, ACC_PUBLIC, name, null, superName, null)
        w.body()
        w.visitEnd()
        return name to w.toByteArray()
    }

    private fun ClassWriter.method(access: Int, name: String, desc: String, code: org.objectweb.asm.MethodVisitor.() -> Unit) {
        visitMethod(access, name, desc, null, null).apply {
            visitCode(); code(); visitMaxs(0, 0); visitEnd()
        }
    }

    /** The dex R8 leaves: written as class files that only dex accepts, then D8. */
    private fun dex(): File {
        val classes = listOf(
            // p0: no constructor (R8 removed `p0() { super() }`).
            cls("p0"),
            // a0(String) keeps its argument; n0 extends a0 without constructors; m0 extends n0.
            cls("a0") {
                visitField(ACC_PUBLIC, "s", "Ljava/lang/String;", null, null).visitEnd()
                method(ACC_PUBLIC, "<init>", "(Ljava/lang/String;)V") {
                    visitVarInsn(ALOAD, 0); visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false)
                    visitVarInsn(ALOAD, 0); visitVarInsn(ALOAD, 1); visitFieldInsn(PUTFIELD, "a0", "s", "Ljava/lang/String;")
                    visitInsn(RETURN)
                }
            },
            cls("n0", "a0"),
            cls("m0", "n0") {
                // m0(String s) { a0.<init>(s + "!") }: the super call skips n0.
                method(ACC_PUBLIC, "<init>", "(Ljava/lang/String;)V") {
                    visitVarInsn(ALOAD, 0)
                    visitVarInsn(ALOAD, 1); visitLdcInsn("!")
                    visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false)
                    visitMethodInsn(INVOKESPECIAL, "a0", "<init>", "(Ljava/lang/String;)V", false)
                    visitInsn(RETURN)
                }
            },
            // h0(p0): the type the allocated object is passed as.
            cls("h0") {
                visitField(ACC_PUBLIC, "p", "Lp0;", null, null).visitEnd()
                method(ACC_PUBLIC, "<init>", "(Lp0;)V") {
                    visitVarInsn(ALOAD, 0); visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false)
                    visitVarInsn(ALOAD, 0); visitVarInsn(ALOAD, 1); visitFieldInsn(PUTFIELD, "h0", "p", "Lp0;")
                    visitInsn(RETURN)
                }
            },
            cls("r0") {
                // static h0 p(): new h0(new p0()), p0 allocated with Object's constructor.
                method(ACC_PUBLIC or ACC_STATIC, "p", "()Lh0;") {
                    visitTypeInsn(NEW, "h0"); visitInsn(DUP)
                    visitTypeInsn(NEW, "p0"); visitInsn(DUP); visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false)
                    visitMethodInsn(INVOKESPECIAL, "h0", "<init>", "(Lp0;)V", false)
                    visitInsn(ARETURN)
                }
                // static a0 n(String): n0 allocated with a0's constructor.
                method(ACC_PUBLIC or ACC_STATIC, "n", "(Ljava/lang/String;)La0;") {
                    visitTypeInsn(NEW, "n0"); visitInsn(DUP); visitVarInsn(ALOAD, 0)
                    visitMethodInsn(INVOKESPECIAL, "a0", "<init>", "(Ljava/lang/String;)V", false)
                    visitInsn(ARETURN)
                }
                // static a0 loop(String, int): n0 allocated before a loop and initialised after it (a phi in dex2jar's IR).
                method(ACC_PUBLIC or ACC_STATIC, "loop", "(Ljava/lang/String;I)La0;") {
                    val top = org.objectweb.asm.Label()
                    visitTypeInsn(NEW, "n0"); visitVarInsn(ASTORE, 2)
                    visitLabel(top)
                    visitIincInsn(1, -1); visitVarInsn(ILOAD, 1); visitJumpInsn(IFGT, top)
                    visitVarInsn(ALOAD, 2); visitVarInsn(ALOAD, 0)
                    visitMethodInsn(INVOKESPECIAL, "a0", "<init>", "(Ljava/lang/String;)V", false)
                    visitVarInsn(ALOAD, 2); visitInsn(ARETURN)
                }
                // static a0 m(String): new m0(s).
                method(ACC_PUBLIC or ACC_STATIC, "m", "(Ljava/lang/String;)La0;") {
                    visitTypeInsn(NEW, "m0"); visitInsn(DUP); visitVarInsn(ALOAD, 0)
                    visitMethodInsn(INVOKESPECIAL, "m0", "<init>", "(Ljava/lang/String;)V", false)
                    visitInsn(ARETURN)
                }
            },
        )
        val classDir = tmp.newFolder("classes")
        val files = classes.map { (name, bytes) -> File(classDir, "$name.class").also { it.writeBytes(bytes) } }
        val dexDir = tmp.newFolder("dex")
        D8.run(
            D8Command.builder().addProgramFiles(files.map { it.toPath() })
                .addLibraryResourceProvider(JdkClassFileProvider.fromSystemJdk())
                .setMinApiLevel(24).setMode(CompilationMode.RELEASE)
                .setOutput(dexDir.toPath(), OutputMode.DexIndexed).build(),
        )
        return File(dexDir, "classes.dex")
    }

    private fun strictLoader(jar: File) = object : ClassLoader(null) {
        override fun findClass(name: String): Class<*> {
            val bytes = ZipFile(jar).use { zip ->
                val entry = zip.getEntry("${name.replace('.', '/')}.class") ?: throw ClassNotFoundException(name)
                zip.getInputStream(entry).readBytes()
            }
            bytes[6] = 0
            bytes[7] = 51
            return defineClass(name, bytes, 0, bytes.size)
        }
    }

    @Test
    fun constructorsR8RemovedAreGivenBack() {
        val jar = File(tmp.newFolder("out"), "ext.jar")
        Dex2JarConverter().convert(dex(), jar)
        val loader = strictLoader(jar)
        val r0 = loader.loadClass("r0")

        val h0 = r0.getMethod("p").invoke(null)
        assertEquals("p0", h0.javaClass.getField("p").get(h0).javaClass.name)

        val n0 = r0.getMethod("n", String::class.java).invoke(null, "x")
        assertEquals("n0", n0.javaClass.name)
        assertEquals("x", n0.javaClass.getField("s").get(n0))

        val looped = r0.getMethod("loop", String::class.java, Int::class.javaPrimitiveType).invoke(null, "z", 3)
        assertEquals("n0", looped.javaClass.name)
        assertEquals("z", looped.javaClass.getField("s").get(looped))

        val m0 = r0.getMethod("m", String::class.java).invoke(null, "y")
        assertEquals("m0", m0.javaClass.name)
        assertEquals("y!", m0.javaClass.getField("s").get(m0))
    }

    /** Extensions read their APK's assets through their class loader (i18n bundles), as on Android. */
    @Test
    fun theApksFilesStayReadableButNotItsSignature() {
        val apk = File(tmp.newFolder("apk"), "ext.apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
            put("classes.dex", dex().readBytes())
            put("assets/i18n/messages_en.properties", "hello=Hello\n".toByteArray())
            put("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n".toByteArray())
            put("META-INF/CERT.SF", "Signature-Version: 1.0\n".toByteArray())
            put("META-INF/CERT.RSA", byteArrayOf(1, 2, 3))
        }
        val jar = File(tmp.newFolder("out2"), "ext.jar")
        Dex2JarConverter().convert(apk, jar)
        URLClassLoader(arrayOf(jar.toURI().toURL()), null).use { loader ->
            val text = loader.getResourceAsStream("assets/i18n/messages_en.properties")!!.use { it.readBytes().decodeToString() }
            assertEquals("hello=Hello\n", text)
            assertNull(loader.getResource("META-INF/CERT.SF"))
            assertNull(loader.getResource("META-INF/CERT.RSA"))
            assertEquals("r0", loader.loadClass("r0").name)
        }
    }
}
