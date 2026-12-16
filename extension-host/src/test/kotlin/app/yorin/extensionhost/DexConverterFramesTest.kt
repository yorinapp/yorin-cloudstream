package app.yorin.extensionhost

import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.JdkClassFileProvider
import com.android.tools.r8.OutputMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes.*
import java.io.File
import java.util.zip.ZipFile

/**
 * An extension built with R8 has short class names in the default package (`c0`, `d0`, `r0`) and its own class
 * hierarchy. The stack map frames dex2jar's output gets must merge two of those types into their common app
 * superclass (and not `java/lang/Object`), or the JVM refuses the class with "Bad type on operand stack". The tests
 * load the converted classes as version 51, which HotSpot verifies by their frames alone: classes of version 50 fall
 * back to the old, inferring verifier when the frames are wrong, which hides the fault (and the iPhone runtime may not
 * have that fallback).
 */
class DexConverterFramesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun cls(name: String, superName: String = "java/lang/Object", interfaces: Array<String> = emptyArray(), access: Int = ACC_PUBLIC, body: ClassWriter.() -> Unit = {}): Pair<String, ByteArray> {
        val w = object : ClassWriter(COMPUTE_FRAMES or COMPUTE_MAXS) {
            override fun getCommonSuperClass(type1: String, type2: String) = "c0"
        }
        w.visit(V1_8, access, name, null, superName, interfaces)
        if (access and ACC_INTERFACE == 0) {
            w.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null).apply {
                visitCode(); visitVarInsn(ALOAD, 0); visitMethodInsn(INVOKESPECIAL, superName, "<init>", "()V", false)
                visitInsn(RETURN); visitMaxs(0, 0); visitEnd()
            }
        }
        w.body()
        w.visitEnd()
        return name to w.toByteArray()
    }

    private fun classes(): List<Pair<String, ByteArray>> {
        // c0: abstract app superclass; d0, e0 extend it (e0 through f0, a deeper chain); i0 an app interface both implement.
        val c0 = cls("c0", access = ACC_PUBLIC or ACC_ABSTRACT)
        val i0 = cls("i0", access = ACC_PUBLIC or ACC_INTERFACE or ACC_ABSTRACT)
        val d0 = cls("d0", "c0", arrayOf("i0"))
        val f0 = cls("f0", "c0")
        val e0 = cls("e0", "f0", arrayOf("i0"))
        // b0(c0) keeps its argument.
        val b0 = cls("b0") {
            visitField(ACC_PUBLIC, "x", "Lc0;", null, null).visitEnd()
            visitMethod(ACC_PUBLIC, "<init>", "(Lc0;)V", null, null).apply {
                visitCode(); visitVarInsn(ALOAD, 0); visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false)
                visitVarInsn(ALOAD, 0); visitVarInsn(ALOAD, 1); visitFieldInsn(PUTFIELD, "b0", "x", "Lc0;")
                visitInsn(RETURN); visitMaxs(0, 0); visitEnd()
            }
        }
        // r0.a(boolean): b0 -- `new b0(z ? new d0() : new e0())`, the two branches meeting in c0.
        val r0 = cls("r0") {
            visitMethod(ACC_PUBLIC or ACC_STATIC, "a", "(Z)Lb0;", null, null).apply {
                val other = org.objectweb.asm.Label()
                val join = org.objectweb.asm.Label()
                visitCode()
                visitTypeInsn(NEW, "b0"); visitInsn(DUP)
                visitVarInsn(ILOAD, 0); visitJumpInsn(IFEQ, other)
                visitTypeInsn(NEW, "d0"); visitInsn(DUP); visitMethodInsn(INVOKESPECIAL, "d0", "<init>", "()V", false)
                visitJumpInsn(GOTO, join)
                visitLabel(other)
                visitTypeInsn(NEW, "e0"); visitInsn(DUP); visitMethodInsn(INVOKESPECIAL, "e0", "<init>", "()V", false)
                visitLabel(join)
                visitMethodInsn(INVOKESPECIAL, "b0", "<init>", "(Lc0;)V", false)
                visitInsn(ARETURN); visitMaxs(0, 0); visitEnd()
            }
        }
        return listOf(c0, i0, d0, f0, e0, b0, r0)
    }

    @Test
    fun branchesMergeAppClassesIntoTheirCommonSuperclass() {
        val classDir = tmp.newFolder("classes")
        val files = classes().map { (name, bytes) -> File(classDir, "$name.class").also { it.writeBytes(bytes) } }
        val dexDir = tmp.newFolder("dex")
        D8.run(
            D8Command.builder().addProgramFiles(files.map { it.toPath() })
                .addLibraryResourceProvider(JdkClassFileProvider.fromSystemJdk())
                .setMinApiLevel(21).setMode(CompilationMode.RELEASE)
                .setOutput(dexDir.toPath(), OutputMode.DexIndexed).build(),
        )
        val jar = File(tmp.newFolder("out"), "ext.jar")
        Dex2JarConverter().convert(File(dexDir, "classes.dex"), jar)

        val strict = object : ClassLoader(null) {
            override fun findClass(name: String): Class<*> {
                val bytes = ZipFile(jar).use { zip -> zip.getInputStream(zip.getEntry("${name.replace('.', '/')}.class")).readBytes() }
                bytes[6] = 0
                bytes[7] = 51
                return defineClass(name, bytes, 0, bytes.size)
            }
        }
        run {
            val r0 = strict.loadClass("r0")
            for (flag in listOf(true, false)) {
                val b0 = r0.getMethod("a", Boolean::class.javaPrimitiveType).invoke(null, flag)
                assertEquals(if (flag) "d0" else "e0", b0.javaClass.getField("x").get(b0).javaClass.name)
            }
        }
    }
}
