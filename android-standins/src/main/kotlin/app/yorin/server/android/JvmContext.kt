package app.yorin.server.android

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The one Android context of Yorin Server: files and cache under [dataDir], preferences as JSON files under
 * `dataDir/shared_prefs/`. Extensions see it through `CloudStreamApp.context` and `Plugin.load(context)`.
 */
class JvmContext(private val dataDir: File) : Context() {
    private val prefs = ConcurrentHashMap<String, JsonSharedPreferences>()
    private val resources = Resources()

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        prefs.computeIfAbsent(name) { JsonSharedPreferences(File(dataDir, "shared_prefs/$it.json")) }

    override fun getFilesDir(): File = File(dataDir, "files").also { it.mkdirs() }

    override fun getCacheDir(): File = File(dataDir, "cache").also { it.mkdirs() }

    override fun getDataDir(): File = dataDir

    override fun getApplicationContext(): Context = this

    override fun getResources(): Resources = resources
}
