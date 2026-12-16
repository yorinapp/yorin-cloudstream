// Ported from yorinapp/yorin apps/android/data/src/main/java/mihon/data/extension/model/ (commit 17c18cccb): the
// JSON forms of a repository index. The protobuf annotations are left out: the host reads JSON only.
package app.yorin.extensionhost

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

interface BaseNetworkExtensionStore {
    fun toExtensionStore(indexUrl: String): ExtensionStore
}

@Serializable
data class NetworkExtensionStore(
    val name: String,
    val badgeLabel: String,
    val signingKey: String,
    val contact: Contact,
    val extensionList: ExtensionList?,
    val extensionListUrl: String?,
) : BaseNetworkExtensionStore {
    @Serializable
    data class Contact(
        val website: String,
        val discord: String?,
    )

    @Serializable
    data class ExtensionList(val extensions: List<Extension>)

    @Serializable
    data class Extension(
        val name: String,
        val packageName: String,
        val resources: Resources,
        val extensionLib: String,
        val versionCode: Long,
        val versionName: String,
        val contentWarning: ContentWarning,
        val sources: List<Source>,
    )

    @Serializable
    data class Resources(
        val apkUrl: String,
        val iconUrl: String,
    )

    @Serializable
    data class Source(
        val id: Long,
        val name: String,
        val language: String,
        val homeUrl: String = "",
        val mirrorUrls: List<String> = emptyList(),
        val message: String? = null,
    )

    @Suppress("Unused")
    enum class ContentWarning {
        @JsonNames("CONTENT_WARNING_UNSPECIFIED")
        UNSPECIFIED,

        @JsonNames("CONTENT_WARNING_SAFE")
        SAFE,

        @JsonNames("CONTENT_WARNING_MIXED")
        MIXED,

        @JsonNames("CONTENT_WARNING_NSFW")
        NSFW,
    }

    override fun toExtensionStore(indexUrl: String): ExtensionStore {
        return ExtensionStore(
            indexUrl = indexUrl,
            name = name,
            badgeLabel = badgeLabel,
            signingKey = signingKey,
            contact = ExtensionStore.Contact(
                website = contact.website,
                discord = contact.discord,
            ),
            isLegacy = false,
            extensionListUrl = extensionListUrl,
        )
    }
}

fun NetworkExtensionStore.ExtensionList.toAvailableExtensions(store: ExtensionStore): List<AvailableExtension> {
    return extensions.map { extension ->
        val lang = extension.sources.map { it.language }.toSet()
        AvailableExtension(
            name = extension.name,
            pkgName = extension.packageName,
            apkUrl = extension.resources.apkUrl,
            iconUrl = extension.resources.iconUrl,
            libVersion = extension.extensionLib.toDouble(),
            versionCode = extension.versionCode,
            versionName = extension.versionName,
            lang = if (lang.size == 1) lang.first() else "all",
            contentWarning = when (extension.contentWarning) {
                NetworkExtensionStore.ContentWarning.SAFE -> ContentWarning.SAFE
                NetworkExtensionStore.ContentWarning.MIXED -> ContentWarning.MIXED
                NetworkExtensionStore.ContentWarning.NSFW -> ContentWarning.NSFW
                else -> ContentWarning.SAFE
            },
            sources = extension.sources.map { source ->
                AvailableExtension.Source(
                    id = source.id,
                    name = source.name,
                    lang = source.language,
                    baseUrl = source.homeUrl,
                )
            },
            store = store,
        )
    }
}

@Serializable
data class NetworkLegacyExtension(
    val name: String,
    val pkg: String,
    val apk: String,
    val lang: String,
    val code: Long,
    val version: String,
    val nsfw: Int,
    val sources: List<Source>?,
) {
    @Serializable
    data class Source(
        val id: Long,
        val lang: String,
        val name: String,
        val baseUrl: String,
    )

    fun toAvailableExtension(store: ExtensionStore, storeBaseUrl: String): AvailableExtension {
        return AvailableExtension(
            name = name.substringAfter("Tachiyomi: ").substringAfter("Aniyomi: "),
            pkgName = pkg,
            apkUrl = "$storeBaseUrl/apk/$apk",
            iconUrl = "$storeBaseUrl/icon/$pkg.png",
            libVersion = version.substringBeforeLast('.').toDouble(),
            versionCode = code,
            versionName = version,
            lang = lang,
            contentWarning = if (nsfw == 1) ContentWarning.NSFW else ContentWarning.SAFE,
            sources = if (sources.isNullOrEmpty()) {
                listOf(
                    AvailableExtension.Source(
                        id = 0,
                        name = name,
                        lang = lang,
                        baseUrl = "",
                    ),
                )
            } else {
                sources.map { source ->
                    AvailableExtension.Source(
                        id = source.id,
                        name = source.name,
                        lang = source.lang,
                        baseUrl = source.baseUrl,
                    )
                }
            },
            store = store,
        )
    }
}

@Serializable
data class NetworkLegacyExtensionRepo(
    @SerialName("index_v2")
    val indexV2: String?,
    val meta: Meta,
) : BaseNetworkExtensionStore {
    @Serializable
    data class Meta(
        val name: String,
        val shortName: String?,
        val website: String,
        val signingKeyFingerprint: String,
    )

    override fun toExtensionStore(indexUrl: String): ExtensionStore {
        return ExtensionStore(
            indexUrl = indexUrl,
            name = meta.name,
            badgeLabel = meta.shortName ?: meta.name,
            signingKey = meta.signingKeyFingerprint,
            contact = ExtensionStore.Contact(
                website = meta.website,
                discord = null,
            ),
            isLegacy = true,
            extensionListUrl = null,
        )
    }
}
