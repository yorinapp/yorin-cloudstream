package app.yorin.extensionhost

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes.*

/**
 * dex2jar sometimes gives a long the slot below a live reference (`astore 8`, then `lstore 7`, then `aload 8`):
 * the long overwrites the reference's slot and the JVM refuses the method. Long and double locals get slots of their
 * own.
 */
class WideLocalsTest {
    /** `static long run(Object lock, long n)`: holds lock in slot 3, stores a long in 2..3, then reads slot 3. */
    private fun overlapping(): ByteArray {
        val cw = ClassWriter(0)
        cw.visit(V1_7, ACC_PUBLIC, "Overlap", null, "java/lang/Object", null)
        val mv = cw.visitMethod(ACC_PUBLIC or ACC_STATIC, "run", "(Ljava/lang/Object;J)J", null, null)
        mv.visitCode()
        mv.visitVarInsn(ALOAD, 0)
        mv.visitVarInsn(ASTORE, 4)
        val skip = Label()
        mv.visitVarInsn(LLOAD, 1)
        mv.visitInsn(L2I)
        mv.visitJumpInsn(IFEQ, skip)
        mv.visitVarInsn(LLOAD, 1)
        mv.visitInsn(LCONST_1)
        mv.visitInsn(LADD)
        mv.visitVarInsn(LSTORE, 3)
        mv.visitVarInsn(LLOAD, 3)
        mv.visitVarInsn(LSTORE, 1)
        mv.visitLabel(skip)
        mv.visitVarInsn(ALOAD, 4)
        mv.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "hashCode", "()I", false)
        mv.visitInsn(POP)
        mv.visitVarInsn(LLOAD, 1)
        mv.visitInsn(LRETURN)
        mv.visitMaxs(4, 5)
        mv.visitEnd()
        cw.visitEnd()
        return cw.toByteArray()
    }

    private fun load(bytes: ByteArray): Class<*> {
        val withFrames = ClassWriter(ClassWriter.COMPUTE_FRAMES).also { ClassReader(bytes).accept(it, ClassReader.SKIP_FRAMES) }.toByteArray()
        return object : ClassLoader(null) {
            fun define() = defineClass("Overlap", withFrames, 0, withFrames.size)
        }.define()
    }

    @Test
    fun aLongNoLongerOverwritesALiveReference() {
        assertThrows(VerifyError::class.java) { load(overlapping()).getMethod("run", Any::class.java, Long::class.java).invoke(null, "x", 1L) }
        val fixed = load(WideLocals.wideLocalsApart(overlapping()))
        assertEquals(2L, fixed.getMethod("run", Any::class.java, Long::class.java).invoke(null, "x", 1L))
        assertEquals(0L, fixed.getMethod("run", Any::class.java, Long::class.java).invoke(null, "x", 0L))
    }
}
