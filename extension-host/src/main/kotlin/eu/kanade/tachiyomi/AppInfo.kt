// From Mihon (apps/android/app/src/main/java/eu/kanade/tachiyomi/AppInfo.kt in yorinapp/yorin), Apache-2.0:
// the version is the extension host's, and the image types are those Mihon's reader lists.
package eu.kanade.tachiyomi

import app.yorin.extensionhost.HostInfo

/**
 * Used by extensions.
 */
@Suppress("UNUSED")
object AppInfo {
    /** @since extension-lib 1.3 */
    fun getVersionCode(): Int = HostInfo.VERSION_CODE

    /** @since extension-lib 1.3 */
    fun getVersionName(): String = HostInfo.VERSION_NAME

    /** @since extension-lib 1.5 */
    fun getSupportedImageMimeTypes(): List<String> = listOf(
        "image/avif", "image/gif", "image/heif", "image/jpeg", "image/jxl", "image/png", "image/webp",
    )
}
