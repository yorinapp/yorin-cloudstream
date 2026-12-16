package app.yorin.extensionhost

import app.cash.quickjs.QuickJs
import app.cash.quickjs.QuickJsException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Extensions evaluate JavaScript with QuickJS (app.cash.quickjs), mostly to unpack a player page's packed script; the
 * host runs it on Rhino with QuickJS's results.
 */
class JsTest {
    @Test
    fun quickJsEvaluates() {
        QuickJs.create().use { js ->
            assertEquals(3, js.evaluate("1 + 2"))
            assertEquals(1.5, js.evaluate("3 / 2"))
            assertEquals("ab", js.evaluate("['a', 'b'].join('')"))
            assertEquals(true, js.evaluate("1 < 2"))
            assertNull(js.evaluate("undefined"))
            assertArrayEquals(arrayOf<Any?>("x", 2), js.evaluate("['x', 2]") as Array<*>)
            js.evaluate("var kept = 'still here'")
            assertEquals("still here", js.evaluate("kept"))
            // A packed script, as players hide their stream address.
            val packed = "eval(function(p,a,c,k,e,d){while(c--)if(k[c])p=p.replace(new RegExp('\\\\b'+c.toString(a)+'\\\\b','g'),k[c]);return p}('0 1=\"2://3.4/5.6\";',7,7,'var|file|https|cdn|example|video|m3u8'.split('|'),0,{}))"
            js.evaluate(packed.replaceFirst("eval(", "var unpacked = ("))
            assertEquals("var file=\"https://cdn.example/video.m3u8\";", js.evaluate("unpacked"))
            assertEquals(5, js.execute(js.compile("2 + 3", "x.js")))
        }
    }

    @Test(expected = QuickJsException::class)
    fun aScriptErrorIsAQuickJsException() {
        QuickJs.create().use { it.evaluate("syntax error here(") }
    }

    @Test
    fun javaScriptEngineEvaluates() {
        val engine = eu.kanade.tachiyomi.network.JavaScriptEngine(android.app.Application())
        assertEquals("ok", kotlinx.coroutines.runBlocking { engine.evaluate<String>("'o' + 'k'") })
    }
}
