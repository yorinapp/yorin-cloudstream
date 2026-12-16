package app.yorin.extensionhost

// The host's forms of Mihon's extension models (yorinapp/yorin apps/android: mihon.domain.extension.model and
// eu.kanade.tachiyomi.extension.model.Extension.Available), with the fields the shared rules need.

/**
 * The two kinds of extensions the host runs: Mihon's manga extensions and Aniyomi's anime extensions. They share the
 * repository formats, the signer check and the loading; their source APIs differ.
 */
enum class ExtensionFamily(val code: String) {
    MANGA("manga"),
    ANIME("anime"),
    ;

    companion object {
        /** Aniyomi's extensions live under this package; Mihon's under `eu.kanade.tachiyomi.extension.`. */
        const val ANIME_PACKAGE_PREFIX = "eu.kanade.tachiyomi.animeextension."

        /**
         * The kind of an extension a repository lists, which says nothing else about it: Aniyomi's package prefix,
         * or its lib version (Aniyomi counts 12, 13, 14, 16, 17; Mihon 1.2 to 1.6).
         */
        fun of(pkgName: String, libVersion: Double): ExtensionFamily =
            if (pkgName.startsWith(ANIME_PACKAGE_PREFIX) || libVersion >= 10.0) ANIME else MANGA
    }
}

enum class ContentWarning {
    SAFE,
    MIXED,
    NSFW,
}

data class ExtensionStore(
    val indexUrl: String,
    val name: String,
    val badgeLabel: String,
    val signingKey: String,
    val contact: Contact,
    val isLegacy: Boolean,
    val extensionListUrl: String?,
) {
    data class Contact(
        val website: String,
        val discord: String?,
    )
}

/** An extension a repository offers. */
data class AvailableExtension(
    val name: String,
    val pkgName: String,
    val versionName: String,
    val versionCode: Long,
    val libVersion: Double,
    val lang: String,
    val contentWarning: ContentWarning,
    val sources: List<Source>,
    val apkUrl: String,
    val iconUrl: String,
    val store: ExtensionStore,
) {
    val family: ExtensionFamily get() = ExtensionFamily.of(pkgName, libVersion)

    data class Source(
        val id: Long,
        val lang: String,
        val name: String,
        val baseUrl: String,
    )
}
