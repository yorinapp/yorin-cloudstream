// Aniyomi's extensions-lib JavaScriptEngine, for the Yorin extension host: QuickJS there, the host's Rhino here
// (app.yorin.extensionhost.Js).
package eu.kanade.tachiyomi.network

import android.content.Context
import app.yorin.extensionhost.Js
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Suppress("UNUSED_PARAMETER", "unused")
class JavaScriptEngine(context: Context) {
    @Suppress("UNCHECKED_CAST")
    suspend fun <T> evaluate(script: String): T = withContext(Dispatchers.IO) {
        Js().use { it.evaluate(script) as T }
    }
}
