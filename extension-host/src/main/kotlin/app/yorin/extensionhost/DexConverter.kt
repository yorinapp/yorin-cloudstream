package app.yorin.extensionhost

import com.googlecode.d2j.Method
import com.googlecode.d2j.Method as DexMethod
import com.googlecode.d2j.converter.IR2JConverter
import com.googlecode.d2j.dex.ClassVisitorFactory
import com.googlecode.d2j.dex.Dex2Asm.ClzCtx
import com.googlecode.d2j.dex.DexExceptionHandler
import com.googlecode.d2j.dex.ExDex2Asm
import com.googlecode.d2j.dex.LambadaNameSafeClassAdapter
import com.googlecode.d2j.node.DexFileNode
import com.googlecode.d2j.node.DexMethodNode
import com.googlecode.d2j.reader.DexFileReader
import com.googlecode.d2j.reader.MultiDexFileReader
import com.googlecode.dex2jar.ir.IrMethod
import com.googlecode.dex2jar.ir.expr.InvokeExpr
import com.googlecode.dex2jar.ir.expr.Local
import com.googlecode.dex2jar.ir.expr.NewExpr
import com.googlecode.dex2jar.ir.expr.PhiExpr
import com.googlecode.dex2jar.ir.expr.Value
import com.googlecode.dex2jar.ir.stmt.AssignStmt
import com.googlecode.dex2jar.ir.stmt.LabelStmt
import com.googlecode.dex2jar.ir.stmt.Stmt
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Turns an APK's dex code into a JVM jar. */
fun interface DexConverter {
    /** Writes the jar for [apk] to [jar]; throws when the code cannot be converted. */
    fun convert(apk: File, jar: File)
}

/**
 * [DexConverter] with dex2jar, as Suwayomi does for Mihon APKs (and Yorin Server for CloudStream `.cs3`). dex2jar
 * writes no stack map frames, which class files from Java 7 on must have, so ASM computes them afterwards; class
 * hierarchies are read from the jar itself and from [hostClasses] (the source API, Kotlin, OkHttp ... and the JDK).
 */
class Dex2JarConverter(private val hostClasses: ClassLoader = Dex2JarConverter::class.java.classLoader) : DexConverter {

    class ConversionException(message: String) : Exception(message)

    private companion object {
        /**
         * ASM's per-class limits for computing frames and maxima (default 10 MB, 100 million operations) are a guard
         * against hostile class files; a few large CloudStream extensions (one class with every provider) pass them.
         * The code is the user's chosen extension, converted once and cached, so the limits are raised.
         */
        const val LIMIT_BYTES = 256 * 1024 * 1024
        const val LIMIT_OPERATIONS = 4_000_000_000L

        val SKIPPED_APK_FILE = Regex("""classes\d*\.dex|.*\.class|META-INF/(MANIFEST\.MF|[^/]+\.(SF|RSA|DSA|EC)|SIG-.*)""", RegexOption.IGNORE_CASE)
    }

    override fun convert(apk: File, jar: File) {
        val errors = ArrayList<String>()
        val handler = object : DexExceptionHandler {
            override fun handleFileException(e: Exception) {
                errors += "file: ${e.message}"
            }

            override fun handleMethodTranslateException(method: Method, node: DexMethodNode, mv: MethodVisitor, e: Exception) {
                errors += "${method.owner}.${method.name}: ${e.message}"
            }
        }
        jar.parentFile?.mkdirs()
        // dex2jar writes into a folder: a jar target would need the zip file system (jdk.zipfs), which the iPhone
        // runtime leaves out.
        val tmp = File(jar.parentFile, jar.name + ".classes")
        tmp.deleteRecursively()
        tmp.mkdirs()
        val constructors = translate(apk.readBytes(), handler, tmp.toPath())
        if (errors.isNotEmpty()) {
            tmp.deleteRecursively()
            throw ConversionException("dex2jar could not convert ${apk.name}: ${errors.take(3).joinToString("; ")}")
        }
        val framed = File(jar.parentFile, jar.name + ".frames")
        try {
            addFrames(tmp, framed, constructors, apkResources(apk))
        } finally {
            tmp.deleteRecursively()
        }
        jar.delete()
        if (!framed.renameTo(jar)) throw ConversionException("cannot write ${jar.name}")
    }

    /**
     * dex2jar's own pipeline (what `Dex2jar.from(bytes)...to(dir)` does with the options Suwayomi uses), with one pass
     * added before dex2jar's: [ForeignConstructors]. Answers the constructors that pass needs added, by class.
     */
    private fun translate(dex: ByteArray, handler: DexExceptionHandler, out: Path): Map<String, Set<String>> {
        val file = DexFileNode()
        try {
            MultiDexFileReader.open(dex).accept(
                file,
                DexFileReader.DONT_SANITIZE_NAMES or DexFileReader.IGNORE_READ_EXCEPTION,
            )
        } catch (e: Exception) {
            handler.handleFileException(e)
        }
        val foreign = ForeignConstructors(file)
        val factory = ClassVisitorFactory { name ->
            val writer = ClassWriter(ClassWriter.COMPUTE_MAXS).apply { setComputeLimits(LIMIT_BYTES, LIMIT_OPERATIONS) }
            val names = LambadaNameSafeClassAdapter(writer, true)
            object : org.objectweb.asm.ClassVisitor(Opcodes.ASM9, names) {
                override fun visitEnd() {
                    super.visitEnd()
                    val target = out.resolve(names.className + ".class")
                    try {
                        Files.createDirectories(target.parent)
                        Files.write(target, writer.toByteArray())
                    } catch (e: Exception) {
                        handler.handleFileException(e)
                    }
                }
            }
        }
        object : ExDex2Asm(handler) {
            override fun optimize(irMethod: IrMethod) {
                foreign.retarget(irMethod)
                super.optimize(irMethod)
            }

            override fun ir2j(irMethod: IrMethod, mv: MethodVisitor, clzCtx: ClzCtx) {
                IR2JConverter().optimizeSynchronized(true).clzCtx(clzCtx).ir(irMethod).asm(mv).convert()
            }
        }.convertDex(file, factory)
        return foreign.added
    }

    /**
     * R8 removes constructors that only call their superclass's, and calls the nearest constructor left instead. Dex
     * allows that; the JVM wants a class's own constructor for `new` and the direct superclass's (or its own) for a
     * constructor's super call. dex2jar keeps the call as it is, and takes the allocated type from the constructor:
     * - `new-instance v0, Lc0;` then `invoke-direct {v0}, Ljava/lang/Object;-><init>()V` becomes `new java/lang/Object`,
     *   an object that is not a `c0` ("Type 'java/lang/Object' ... is not assignable to 'c0'");
     * - in `B.<init>`, `invoke-direct {p0}, LA;-><init>()V` with `B extends C extends A` stays a call to `A.<init>`
     *   ("Bad <init> method call").
     * [retarget] calls `c0.<init>()V` (and `C.<init>()V`) instead, and [added] lists the constructors to give each
     * class: one per class between it and the class whose constructor dex called, each passing its arguments to its
     * direct superclass's. A class that has a constructor with those parameters of its own is left as it is.
     */
    internal class ForeignConstructors(file: DexFileNode) {
        private val classes = file.clzs.associateBy { it.className }
        val added = HashMap<String, MutableSet<String>>()

        fun retarget(ir: IrMethod) {
            // Each local's definitions: assignments, and the phis at labels (a value kept across a loop).
            val defs = HashMap<Local, MutableList<Value>>()
            for (stmt in ir.stmts) {
                if (stmt is AssignStmt && stmt.op1 is Local) defs.getOrPut(stmt.op1 as Local) { ArrayList() } += stmt.op2
                if (stmt is LabelStmt) {
                    for (phi in stmt.phis.orEmpty()) {
                        if (phi.op1 is Local) defs.getOrPut(phi.op1 as Local) { ArrayList() } += phi.op2
                    }
                }
            }
            for (stmt in ir.stmts) {
                if (stmt.st != Stmt.ST.VOID_INVOKE) continue
                val invoke = stmt.op as? InvokeExpr ?: continue
                if (invoke.vt != Value.VT.INVOKE_SPECIAL || invoke.name != "<init>") continue
                val receiver = origin(invoke.ops.firstOrNull(), defs, HashSet()) ?: continue
                if (receiver === LOOP) continue
                // The class whose constructor the JVM wants called.
                val target = when {
                    receiver is NewExpr -> receiver.type
                    receiver.vt == Value.VT.THIS_REF && ir.name == "<init>" && invoke.owner != ir.owner ->
                        classes[ir.owner]?.superClass ?: continue
                    else -> continue
                }
                if (target == invoke.owner) continue
                val desc = invoke.method.desc
                val chain = chain(target, invoke.owner, desc) ?: continue
                for (cls in chain) added.getOrPut(internal(cls)) { HashSet() } += desc
                invoke.method = DexMethod(target, "<init>", invoke.method.proto)
            }
        }

        /**
         * Where [value] comes from, through copies and phis: the one `new` (or `this`) every path gives it, else null.
         * Dex's verifier allows one allocation per uninitialised register, so a receiver has one.
         */
        private fun origin(value: Value?, defs: Map<Local, List<Value>>, visiting: MutableSet<Local>): Value? {
            return when {
                value is Local -> {
                    if (!visiting.add(value)) return LOOP
                    val sources = defs[value]
                    if (sources.isNullOrEmpty()) return null
                    one(sources.map { origin(it, defs, visiting) ?: return null })
                }
                value is PhiExpr -> one(value.ops.map { origin(it, defs, visiting) ?: return null })
                else -> value
            }
        }

        private fun one(origins: List<Value>): Value? {
            val real = origins.filter { it !== LOOP }.distinct()
            return when (real.size) {
                0 -> LOOP
                1 -> real[0]
                else -> null
            }
        }

        /**
         * The classes from [target] up to (not including) [constructorOwner]; null when [constructorOwner] is not a
         * superclass, or a class on the way is not the extension's or has its own constructor [desc].
         */
        private fun chain(target: String, constructorOwner: String, desc: String): List<String>? {
            val out = ArrayList<String>()
            var cls = target
            while (cls != constructorOwner) {
                val node = classes[cls] ?: return null
                if (node.access and Opcodes.ACC_INTERFACE != 0) return null
                if (node.methods.orEmpty().any { it.method.name == "<init>" && it.method.desc == desc }) return null
                out += cls
                cls = node.superClass ?: return null
            }
            return out
        }

        private fun internal(descriptor: String) = descriptor.removePrefix("L").removeSuffix(";")

        private companion object {
            /** A path that only comes back to a local being resolved. */
            val LOOP: Value = NewExpr("")
        }
    }

    /**
     * The APK's other files, which an extension reads through its class loader as on Android (the APK is its class
     * path there): `assets/` (i18n bundles such as `assets/i18n/messages_en.properties`), Java resources. Not the
     * dex code, and not the APK's signature files, which would make the jar a wrongly signed one.
     */
    private fun apkResources(apk: File): Map<String, ByteArray> {
        val zip = try {
            ZipFile(apk)
        } catch (e: java.io.IOException) {
            return emptyMap() // a bare .dex
        }
        return zip.use {
            it.entries().asSequence()
                .filter { e -> !e.isDirectory && !e.name.startsWith("/") && ".." !in e.name.split('/') }
                .filterNot { e -> SKIPPED_APK_FILE.matches(e.name) }
                .associate { e -> e.name to it.getInputStream(e).use { s -> s.readBytes() } }
        }
    }

    private fun addFrames(input: File, output: File, constructors: Map<String, Set<String>>, resources: Map<String, ByteArray>) {
        val files = resources + input.walkTopDown().filter { it.isFile }
            .associate { it.relativeTo(input).invariantSeparatorsPath to it.readBytes() }
        val classes = files.filterKeys { it.endsWith(".class") }.mapKeys { it.key.removeSuffix(".class") }
        val hierarchy = Hierarchy(classes, hostClasses)
        ZipOutputStream(output.outputStream()).use { out ->
            for ((name, bytes) in files.toSortedMap()) {
                out.putNextEntry(ZipEntry(name))
                out.write(if (name.endsWith(".class")) withFrames(bytes, hierarchy, constructors) else bytes)
                out.closeEntry()
            }
        }
    }

    private fun withFrames(bytes: ByteArray, hierarchy: Hierarchy, constructors: Map<String, Set<String>>): ByteArray {
        val reader = ClassReader(WideLocals.wideLocalsApart(bytes))
        val writer = object : ClassWriter(COMPUTE_FRAMES) {
            override fun getCommonSuperClass(type1: String, type2: String) = hierarchy.commonSuperClass(type1, type2)
        }
        writer.setComputeLimits(LIMIT_BYTES, LIMIT_OPERATIONS)
        // Dex does not say whether a method's owner is an interface; class files must (InterfaceMethodref).
        val fixer = object : org.objectweb.asm.ClassVisitor(Opcodes.ASM9, writer) {
            override fun visitMethod(access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?): MethodVisitor {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
                return object : MethodVisitor(Opcodes.ASM9, mv) {
                    override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) {
                        val itf = isInterface || (opcode != Opcodes.INVOKEVIRTUAL && hierarchy.isInterface(owner))
                        super.visitMethodInsn(opcode, owner, name, descriptor, itf)
                    }
                }
            }

            override fun visitEnd() {
                // The constructors ForeignConstructors calls: each passes its arguments to its superclass's.
                for (desc in constructors[reader.className].orEmpty().sorted()) {
                    val mv = super.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_SYNTHETIC, "<init>", desc, null, null)
                    mv.visitCode()
                    mv.visitVarInsn(Opcodes.ALOAD, 0)
                    var slot = 1
                    for (arg in Type.getArgumentTypes(desc)) {
                        mv.visitVarInsn(arg.getOpcode(Opcodes.ILOAD), slot)
                        slot += arg.size
                    }
                    mv.visitMethodInsn(Opcodes.INVOKESPECIAL, reader.superName, "<init>", desc, false)
                    mv.visitInsn(Opcodes.RETURN)
                    mv.visitMaxs(0, 0)
                    mv.visitEnd()
                }
                super.visitEnd()
            }
        }
        reader.accept(fixer, ClassReader.SKIP_FRAMES)
        return writer.toByteArray()
    }

    /** Superclasses and interfaces read from class bytes, without loading (and so initialising) any class. */
    private class Hierarchy(private val own: Map<String, ByteArray>, private val host: ClassLoader) {
        private class Info(val superName: String?, val interfaces: List<String>, val isInterface: Boolean)

        private val cache = HashMap<String, Info?>()

        private fun info(name: String): Info? = cache.getOrPut(name) {
            val bytes = own[name] ?: (host.getResourceAsStream("$name.class") ?: ClassLoader.getSystemResourceAsStream("$name.class"))
                ?.use { it.readBytes() }
                ?: return@getOrPut null
            val reader = ClassReader(bytes)
            Info(reader.superName, reader.interfaces.toList(), reader.access and Opcodes.ACC_INTERFACE != 0)
        }

        private fun supertypes(name: String): Set<String> {
            val out = LinkedHashSet<String>()
            val queue = ArrayDeque(listOf(name))
            while (queue.isNotEmpty()) {
                val n = queue.removeFirst()
                if (!out.add(n)) continue
                val i = info(n) ?: continue
                i.superName?.let(queue::add)
                queue.addAll(i.interfaces)
            }
            return out
        }

        fun isInterface(name: String): Boolean = !name.startsWith("[") && info(name)?.isInterface == true

        fun commonSuperClass(type1: String, type2: String): String {
            if (type2 in supertypes(type1)) return type2
            if (type1 in supertypes(type2)) return type1
            if (info(type1)?.isInterface != false || info(type2)?.isInterface != false) return "java/lang/Object"
            var t: String? = type1
            val of2 = supertypes(type2)
            while (t != null) {
                if (t in of2) return t
                t = info(t)?.superName
            }
            return "java/lang/Object"
        }
    }
}

internal object WideLocals {
    /**
     * dex2jar's register allocation sometimes puts a long or double in slot n while slot n + 1 holds another live
     * value: `astore 8` (a monitor's lock), later `lstore 7`, then `aload 8; monitorexit`. The JVM refuses the method
     * ("Bad local variable type ... Type top (current frame, locals[8])"). It depends on hash order, so the same APK
     * converts well one time and not the next. Every long and double local (not a parameter) gets a pair of slots
     * of its own past the method's others, which nothing else uses.
     */
    fun wideLocalsApart(bytes: ByteArray): ByteArray {
        val maxLocals = HashMap<String, Int>()
        ClassReader(bytes).accept(object : org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
            override fun visitMethod(access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<out String>?) =
                object : MethodVisitor(Opcodes.ASM9) {
                    override fun visitMaxs(maxStack: Int, locals: Int) {
                        maxLocals[name + descriptor] = locals
                    }
                }
        }, ClassReader.SKIP_FRAMES)
        val writer = ClassWriter(0)
        ClassReader(bytes).accept(object : org.objectweb.asm.ClassVisitor(Opcodes.ASM9, writer) {
            override fun visitMethod(access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<out String>?): MethodVisitor {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
                val params = (Type.getArgumentsAndReturnSizes(descriptor) shr 2) - (if (access and Opcodes.ACC_STATIC != 0) 1 else 0)
                val base = maxLocals[name + descriptor] ?: return mv
                return object : MethodVisitor(Opcodes.ASM9, mv) {
                    private val slots = HashMap<Int, Int>()
                    private var next = base

                    private fun wide(slot: Int) = if (slot < params) slot else slots.getOrPut(slot) { next.also { next += 2 } }

                    override fun visitVarInsn(opcode: Int, slot: Int) = when (opcode) {
                        Opcodes.LLOAD, Opcodes.DLOAD, Opcodes.LSTORE, Opcodes.DSTORE -> super.visitVarInsn(opcode, wide(slot))
                        else -> super.visitVarInsn(opcode, slot)
                    }

                    override fun visitLocalVariable(name: String?, descriptor: String, signature: String?, start: org.objectweb.asm.Label?, end: org.objectweb.asm.Label?, index: Int) {
                        val wideIndex = if ((descriptor == "J" || descriptor == "D") && index in slots) slots.getValue(index) else index
                        super.visitLocalVariable(name, descriptor, signature, start, end, wideIndex)
                    }

                    override fun visitMaxs(maxStack: Int, maxLocals: Int) = super.visitMaxs(maxStack, maxOf(maxLocals, next))
                }
            }
        }, ClassReader.SKIP_FRAMES)
        return writer.toByteArray()
    }
}
