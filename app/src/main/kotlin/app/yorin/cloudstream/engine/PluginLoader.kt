package app.yorin.cloudstream.engine

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.plugins.BasePlugin
import java.io.File

/** A loaded `.cs3`: the plugin instance and the providers it registered. */
class LoadedPlugin(
    val plugin: BasePlugin,
    val apis: List<MainAPI>,
    val hasSettings: Boolean,
)

interface PluginLoader {
    /** @throws Throwable with a useful message when the file can't be loaded */
    fun load(file: File): LoadedPlugin

    fun unload(loaded: LoadedPlugin)
}
