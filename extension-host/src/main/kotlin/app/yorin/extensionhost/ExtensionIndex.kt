// Ported from yorinapp/yorin apps/android/data/src/main/java/mihon/data/extension/host/ExtensionIndex.kt (commit
// 17c18cccb; index_v2 and resolve from branch contracts/index-v2), the reference implementation; golden cases in
// contracts/fixtures/extension-host (copied to the test resources).
package app.yorin.extensionhost

import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * Reads an extension repository: legacy `repo.json` (with `meta.signingKeyFingerprint`), the legacy
 * `index.min.json` list, and the store index with its extension list, in JSON or as Mihon's protobuf `index_v2`
 * (`index.pb`, usually gzipped; [ProtoIndex]). Pure apart from the fetch it is given, so the host and Android's
 * `ExtensionStoreService` read them the same way; golden cases in `contracts/fixtures/extension-host`
 * (`repo-index.json`, `repo-index-v2.json`, `repo-resolve.json`).
 */
object ExtensionIndex {

    sealed interface Result {
        /** A store; [extensionList] is set when the store index carries its extensions inline. */
        data class Store(
            val store: ExtensionStore,
            val extensionList: NetworkExtensionStore.ExtensionList?,
        ) : Result

        /** A legacy `repo.json` with `index_v2`: the store at [url] replaces it. */
        data class Follow(val url: String) : Result

        /** A legacy `index.min.json` list: the store is the `repo.json` at [repoUrl]. */
        data class LegacyList(val repoUrl: String) : Result
    }

    /** What the address [url] answered with [body]. Throws [IllegalArgumentException] for anything else. */
    fun read(json: Json, url: String, body: String): Result {
        return when (body.firstOrNull()) {
            '[' -> Result.LegacyList(legacyRepoUrl(url))
            '{' -> {
                val store = decodeObject(json, body)
                if (store is NetworkLegacyExtensionRepo && store.indexV2 != null) {
                    Result.Follow(store.indexV2)
                } else {
                    Result.Store(store.toExtensionStore(url), (store as? NetworkExtensionStore)?.extensionList)
                }
            }
            else -> throw IllegalArgumentException("Not a JSON extension index")
        }
    }

    /**
     * What the address [url] answered with [bytes]: gunzipped first when it is gzip, then JSON ([read] above) when
     * it starts with `[` or `{`, otherwise a protobuf store index. Throws [IllegalArgumentException] for anything
     * else.
     */
    fun read(json: Json, url: String, bytes: ByteArray): Result {
        val body = gunzip(bytes)
        if (isJson(body)) return read(json, url, body.decodeToString().trimStart('\uFEFF').trimStart())
        val store = protoOf(body) { ProtoIndex.store(body, it) }
        return Result.Store(store.toExtensionStore(url), store.extensionList)
    }

    /** The extensions of a store from its separate extension list [bytes], JSON or protobuf, gzipped or not. */
    fun storeExtensions(json: Json, store: ExtensionStore, bytes: ByteArray): List<AvailableExtension> {
        val body = gunzip(bytes)
        if (isJson(body)) return storeExtensions(json, store, body.decodeToString().trimStart('\uFEFF').trimStart())
        return protoOf(body) { ProtoIndex.extensionList(body, it) }.toAvailableExtensions(store)
    }

    /** [read] with Mihon's schema, else Aniyomi's (the host is not told which family a repository is). */
    private fun <T> protoOf(body: ByteArray, read: (ProtoIndex.Family) -> T): T = try {
        read(ProtoIndex.Family.MIHON)
    } catch (mihon: IllegalArgumentException) {
        try {
            read(ProtoIndex.Family.ANIYOMI)
        } catch (_: IllegalArgumentException) {
            throw mihon
        }
    }

    /**
     * The store the user's [url] leads to: a legacy list leads to its `repo.json`, whose `index_v2` (when set) leads
     * to the store that replaces it, so `index_v2` wins over `index.min.json`. Each fetch follows [RepoRedirects]
     * through [get]. The store keeps the address asked for, not where its redirects ended.
     */
    fun resolveStore(json: Json, url: String, get: (String) -> RepoRedirects.Answer): Result.Store {
        return resolveStore(json, url, get, followIndexV2 = true)
    }

    private fun resolveStore(json: Json, url: String, get: (String) -> RepoRedirects.Answer, followIndexV2: Boolean): Result.Store {
        var address = url
        repeat(MAX_INDEX_HOPS) {
            val body = RepoRedirects.fetch(address, get)
            when (val read = read(json, address, body)) {
                // A repo.json without a usable `index_v2` is still a legacy repository, so its `index.min.json` list
                // does: the store of `repo.json` itself.
                is Result.Follow -> if (followIndexV2) {
                    address = read.url
                } else {
                    return Result.Store(decodeObject(json, body.decodeToString().trimStart('\uFEFF').trimStart()).toExtensionStore(address), null)
                }
                is Result.LegacyList -> address = read.repoUrl
                is Result.Store -> return read
            }
        }
        throw IllegalArgumentException("Too many hops between repository indexes from $url")
    }

    /** The extensions of [store]: from its separate list, its own store index, or the legacy `index.min.json`. */
    fun extensions(json: Json, store: ExtensionStore, get: (String) -> RepoRedirects.Answer): List<AvailableExtension> {
        val listUrl = store.extensionListUrl
        return when {
            listUrl != null -> storeExtensions(json, store, RepoRedirects.fetch(listUrl, get))
            !store.isLegacy -> {
                val read = read(json, store.indexUrl, RepoRedirects.fetch(store.indexUrl, get))
                val list = (read as? Result.Store)?.extensionList
                    ?: throw IllegalArgumentException("${store.indexUrl} has no extension list")
                list.toAvailableExtensions(store)
            }
            else -> {
                val body = RepoRedirects.fetch("${legacyBaseUrl(store)}/index.min.json", get)
                legacyExtensions(json, store, body.decodeToString().trimStart('\uFEFF').trimStart())
            }
        }
    }

    /** [resolveStore] and then its extensions (the inline ones when the store index has them). */
    fun resolve(
        json: Json,
        url: String,
        get: (String) -> RepoRedirects.Answer,
    ): Pair<ExtensionStore, List<AvailableExtension>> {
        try {
            val read = resolveStore(json, url, get, followIndexV2 = true)
            val extensions = read.extensionList?.toAvailableExtensions(read.store) ?: extensions(json, read.store, get)
            return read.store to extensions
        } catch (e: IllegalArgumentException) {
            // The `index_v2` of a legacy repository could not be read (a protobuf schema we do not know, a broken
            // file): its JSON list is still there.
            val legacy = try {
                resolveStore(json, url, get, followIndexV2 = false)
            } catch (_: IllegalArgumentException) {
                throw e
            }
            if (!legacy.store.isLegacy) throw e
            return legacy.store to extensions(json, legacy.store, get)
        }
    }

    /** [bytes] unpacked when they start with the gzip magic `1f 8b`. */
    fun gunzip(bytes: ByteArray): ByteArray {
        if (bytes.size < 2 || bytes[0] != 0x1F.toByte() || bytes[1] != 0x8B.toByte()) return bytes
        return try {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        } catch (e: IOException) {
            throw IllegalArgumentException("Broken gzip body", e)
        }
    }

    private fun isJson(bytes: ByteArray): Boolean {
        val bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        var i = if (bom) 3 else 0
        while (i < bytes.size && bytes[i].toInt().toChar() in " \t\r\n") i++
        return i < bytes.size && (bytes[i] == '['.code.toByte() || bytes[i] == '{'.code.toByte())
    }

    private const val MAX_INDEX_HOPS = 5

    /** The `repo.json` next to a legacy `index.min.json`. */
    fun legacyRepoUrl(indexUrl: String): String {
        if (!indexUrl.endsWith("/index.min.json")) {
            throw IllegalArgumentException("Provided legacy store url is not valid")
        }
        return indexUrl.replace("/index.min.json", "/repo.json")
    }

    /** A JSON object: legacy `repo.json` when it has `meta`, otherwise a store index. */
    fun decodeObject(json: Json, body: String): BaseNetworkExtensionStore {
        return try {
            json.decodeFromString<NetworkLegacyExtensionRepo>(body)
        } catch (_: IllegalArgumentException) {
            json.decodeFromString<NetworkExtensionStore>(body)
        }
    }

    /** The extensions of a legacy [store] from its `index.min.json` [body]. */
    fun legacyExtensions(json: Json, store: ExtensionStore, body: String): List<AvailableExtension> {
        val storeBaseUrl = legacyBaseUrl(store)
        return json.decodeFromString<List<NetworkLegacyExtension>>(body)
            .map { it.toAvailableExtension(store, storeBaseUrl) }
    }

    /** The extensions of a store from its separate extension list [body] (`{"extensions": [...]}`). */
    fun storeExtensions(json: Json, store: ExtensionStore, body: String): List<AvailableExtension> {
        return json.decodeFromString<NetworkExtensionStore.ExtensionList>(body).toAvailableExtensions(store)
    }

    fun legacyBaseUrl(store: ExtensionStore): String = store.indexUrl.removeSuffix("/repo.json")
}
