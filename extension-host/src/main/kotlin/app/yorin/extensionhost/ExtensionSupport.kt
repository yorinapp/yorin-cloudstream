// Ported from yorinapp/yorin apps/android/data/src/main/java/mihon/data/extension/host/ExtensionSupport.kt (commit 17c18cccb),
// the reference implementation; golden cases in contracts/fixtures/extension-host (copied to the test resources).
package app.yorin.extensionhost


/**
 * Whether an installed extension may run, from its manifest metadata and signatures. The checks before loading
 * any class in Android's `ExtensionLoader`, kept pure so the shared extension host decides the same way; golden cases in
 * `contracts/fixtures/extension-host/support-check.json`.
 */
object ExtensionSupport {

    /** Mihon's extensions-lib versions the host runs. */
    val SUPPORTED_LIB_VERSIONS = listOf(1.4, 1.6)

    /** Aniyomi's extensions-lib versions the host runs, as Aniyomi's own loader (14, 16 and 17). */
    val SUPPORTED_ANIME_LIB_VERSIONS = listOf(14.0, 16.0, 17.0)

    fun supportedLibVersions(family: ExtensionFamily): List<Double> = when (family) {
        ExtensionFamily.MANGA -> SUPPORTED_LIB_VERSIONS
        ExtensionFamily.ANIME -> SUPPORTED_ANIME_LIB_VERSIONS
    }

    enum class Reason(val code: String) {
        Ok("ok"),
        Malformed("malformed"),
        UnsupportedLibVersion("unsupportedLibVersion"),
        Unsigned("unsigned"),
        Untrusted("untrusted"),
        Filtered("filtered"),
    }

    /** The manifest metadata the checks read; null fields are absent keys. */
    data class Metadata(
        val extensionLib: Float?,
        val sourceClass: String?,
        val nsfw: Int?,
        val contentWarning: Int?,
    )

    data class Verdict(val reason: Reason, val libVersion: Double?, val contentWarning: ContentWarning) {
        val supported: Boolean get() = reason == Reason.Ok
    }

    /**
     * [metadata] null means the package has none. [allowedContentWarnings] null means installed extensions are not
     * filtered by content warning. [isTrusted] is only asked for a signed package. [family] picks the lib versions:
     * an Aniyomi extension's metadata are read from its own keys ([ApkInfo.Keys]) into the same [Metadata].
     */
    fun check(
        metadata: Metadata?,
        versionName: String?,
        signatures: List<String>,
        isTrusted: () -> Boolean,
        allowedContentWarnings: Set<ContentWarning>?,
        family: ExtensionFamily = ExtensionFamily.MANGA,
    ): Verdict {
        val contentWarning = contentWarning(metadata)
        if (metadata == null || versionName.isNullOrEmpty()) return Verdict(Reason.Malformed, null, contentWarning)

        val libVersion = libVersion(metadata.extensionLib, versionName)
        val reason = when {
            libVersion == null || libVersion !in supportedLibVersions(family) -> Reason.UnsupportedLibVersion
            signatures.isEmpty() -> Reason.Unsigned
            !isTrusted() -> Reason.Untrusted
            allowedContentWarnings != null && contentWarning !in allowedContentWarnings -> Reason.Filtered
            metadata.sourceClass.isNullOrBlank() -> Reason.Malformed
            else -> Reason.Ok
        }
        return Verdict(reason, libVersion, contentWarning)
    }

    /** `tachiyomix.extensionLib`, else the version name without its last part. */
    fun libVersion(extensionLib: Float?, versionName: String): Double? {
        return extensionLib
            ?.takeUnless { it == 0.0f }
            ?.toString()
            ?.toDouble()
            ?: versionName.substringBeforeLast('.').toDoubleOrNull()
    }

    fun contentWarning(metadata: Metadata?): ContentWarning = when {
        metadata == null -> ContentWarning.SAFE
        metadata.contentWarning != null -> when (metadata.contentWarning) {
            1 -> ContentWarning.MIXED
            2 -> ContentWarning.NSFW
            else -> ContentWarning.SAFE
        }
        metadata.nsfw == 1 -> ContentWarning.NSFW
        else -> ContentWarning.SAFE
    }

    /** A store's key among [signatures], or the user trusted this version with its last signature. */
    fun isTrusted(
        pkgName: String,
        versionCode: Long,
        signatures: List<String>,
        storeSigningKeys: Collection<String>,
        trustedExtensions: Set<String>,
    ): Boolean {
        return storeSigningKeys.any { it in signatures } ||
            "$pkgName:$versionCode:${signatures.last()}" in trustedExtensions
    }
}
