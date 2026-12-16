package app.yorin.extensionhost

import org.mozilla.javascript.ConsString
import org.mozilla.javascript.Context
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.Undefined

/**
 * The JavaScript engine extensions get (QuickJS on Android): Rhino, interpreted, so it needs no native code and
 * generates no classes. One instance is one global scope; results come back as QuickJS's Java binding gives them:
 * null, Boolean, Integer or Double, String, and arrays as `Object[]`.
 */
class Js : AutoCloseable {
    private val scope: Scriptable = enter { it.initStandardObjects() }

    class Failure(message: String, cause: Throwable?) : RuntimeException(message, cause)

    fun evaluate(script: String, fileName: String = "?"): Any? = enter { cx ->
        try {
            convert(cx.evaluateString(scope, script, fileName, 1, null))
        } catch (e: RhinoException) {
            throw Failure(e.details() ?: e.message ?: "JavaScript error", e)
        }
    }

    override fun close() {
    }

    private fun <T> enter(block: (Context) -> T): T {
        val cx = Context.enter()
        try {
            cx.isInterpretedMode = true
            cx.languageVersion = Context.VERSION_ES6
            return block(cx)
        } finally {
            Context.exit()
        }
    }

    private fun convert(value: Any?): Any? = when (value) {
        null, is Undefined -> null
        is ConsString, is CharSequence -> value.toString()
        is Boolean -> value
        is Number -> {
            val d = value.toDouble()
            if (d == Math.rint(d) && d >= Int.MIN_VALUE && d <= Int.MAX_VALUE && !(d == 0.0 && 1 / d < 0)) d.toInt() else d
        }
        is NativeArray -> Array(value.length.toInt()) { convert(value[it]) }
        is Scriptable -> Context.toString(value)
        else -> value
    }
}
