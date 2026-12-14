package app.yorin.cloudstream.repo

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.net.URI

/** Reads CloudStream's `repo.json` and `plugins.json`. Lenient: unknown and missing fields are fine. */
object RepositoryParser {
    private val mapper = ObjectMapper()

    /** `cloudstreamrepo://host/path` and `https://cs.repo/?host/path` links become plain https urls. */
    fun normalizeUrl(input: String): String? {
        val url = input.trim()
        return when {
            url.startsWith("http://", true) || url.startsWith("https://", true) -> url
            url.startsWith("cloudstreamrepo://", true) -> "https://" + url.substring("cloudstreamrepo://".length)
            else -> null
        }
    }

    /** Null when [json] isn't a CloudStream `repo.json`. */
    fun parseRepo(json: String): RepoManifest? {
        val root = readTree(json) ?: return null
        if (!root.isObject) return null
        val lists = root.get("pluginLists")
        if (lists == null || !lists.isArray) return null
        return RepoManifest(
            name = root.text("name") ?: "",
            description = root.text("description"),
            iconUrl = root.text("iconUrl"),
            manifestVersion = root.get("manifestVersion")?.asInt(1) ?: 1,
            pluginLists = lists.mapNotNull { if (it.isTextual) it.asText() else null },
        )
    }

    /** The entries of one `plugins.json`; entries without a url or an internal name are skipped. */
    fun parsePlugins(json: String): List<SitePlugin> {
        val root = readTree(json) ?: return emptyList()
        if (!root.isArray) return emptyList()
        return root.mapNotNull { node ->
            if (!node.isObject) return@mapNotNull null
            val url = node.text("url") ?: return@mapNotNull null
            val internalName = node.text("internalName") ?: return@mapNotNull null
            SitePlugin(
                url = url,
                status = node.get("status")?.asInt(1) ?: 1,
                version = node.get("version")?.asInt(0) ?: 0,
                apiVersion = node.get("apiVersion")?.asInt(1) ?: 1,
                name = node.text("name") ?: internalName,
                internalName = internalName,
                authors = node.get("authors")?.takeIf { it.isArray }?.mapNotNull { it.textOrNull() } ?: emptyList(),
                description = node.text("description"),
                repositoryUrl = node.text("repositoryUrl"),
                tvTypes = node.get("tvTypes")?.takeIf { it.isArray }?.mapNotNull { it.textOrNull() } ?: emptyList(),
                language = node.text("language"),
                iconUrl = node.text("iconUrl"),
                fileSize = node.get("fileSize")?.takeIf { it.isNumber }?.asLong(),
                fileHash = node.text("fileHash"),
            )
        }
    }

    /** Only `.cs3` entries are CloudStream extensions; a list of SkyStream plugins has none. */
    fun isCs3(plugin: SitePlugin): Boolean =
        plugin.url.substringBefore('?').substringBefore('#').endsWith(".cs3", ignoreCase = true)

    /** [reference] resolved against [base] (plugin list urls and plugin urls may be relative). */
    fun resolve(base: String, reference: String): String =
        try {
            URI(base).resolve(reference).toString()
        } catch (_: Exception) {
            reference
        }

    /** `sha256-abc` and `ABC` compare equal to `abc`. */
    fun sameHash(expected: String, actualHex: String): Boolean =
        expected.trim().removePrefix("sha256-").removePrefix("sha256:").equals(actualHex, ignoreCase = true)

    private fun readTree(json: String): JsonNode? = try {
        mapper.readTree(json)
    } catch (_: Exception) {
        null
    }

    private fun JsonNode.text(field: String): String? = get(field)?.textOrNull()

    private fun JsonNode.textOrNull(): String? =
        if (isTextual) asText().takeIf { it.isNotBlank() } else null
}
