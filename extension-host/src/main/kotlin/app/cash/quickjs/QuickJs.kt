// QuickJS's Java binding (app.cash.quickjs, Apache-2.0), which Mihon's and Aniyomi's apps provide to extensions, for
// the Yorin extension host: the same calls over Rhino (app.yorin.extensionhost.Js).
package app.cash.quickjs

import app.yorin.extensionhost.Js
import java.io.Closeable

class QuickJsException(message: String?, cause: Throwable? = null) : RuntimeException(message, cause)

class QuickJs private constructor() : Closeable {
    private val js = Js()

    fun evaluate(script: String, fileName: String): Any? = try {
        js.evaluate(script, fileName)
    } catch (e: Js.Failure) {
        throw QuickJsException(e.message, e)
    }

    fun evaluate(script: String): Any? = evaluate(script, "?")

    /** "Bytecode" here is the script's source, run again by [execute]. */
    fun compile(sourceCode: String, fileName: String): ByteArray = sourceCode.toByteArray()

    fun execute(bytecode: ByteArray): Any? = evaluate(bytecode.decodeToString())

    override fun close() = js.close()

    companion object {
        @JvmStatic
        fun create(): QuickJs = QuickJs()
    }
}
