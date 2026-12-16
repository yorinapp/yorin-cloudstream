package app.yorin.cloudstream.admin

import app.yorin.cloudstream.stremio.StremioAddon

/** The `Extension` object of Bridge interface v1. */
data class ExtensionView(
    val internalName: String,
    val name: String,
    val version: Int,
    val installedVersion: Int?,
    val tvTypes: List<String>,
    val language: String?,
    val iconUrl: String?,
    val description: String?,
    val status: Int,
    val hasSettings: Boolean,
    val error: String?,
)

data class RepoView(
    val url: String,
    val name: String,
    val description: String?,
    val extensions: List<ExtensionView>,
)

/** An entry of `GET addons` before the manifest url is known. */
data class AddonInfo(val internalName: String, val name: String)

/** A request the service can't fulfil; [status] is the HTTP status the admin API answers with. */
class ApiException(val status: Int, message: String) : Exception(message)

/** What the admin API and the add-on routes need from the engine. Implemented by [app.yorin.cloudstream.engine.Engine]. */
interface ExtensionService {
    suspend fun repos(refresh: Boolean): List<RepoView>

    /** @throws ApiException 400 when [url] isn't a CloudStream repository */
    suspend fun addRepo(url: String): RepoView

    suspend fun removeRepo(url: String): Boolean

    suspend fun install(repoUrl: String, internalName: String): ExtensionView

    suspend fun update(repoUrl: String, internalName: String): ExtensionView

    suspend fun uninstall(internalName: String): Boolean

    /** Installed extensions that loaded. */
    suspend fun addons(): List<AddonInfo>

    suspend fun addon(internalName: String): StremioAddon?
}
