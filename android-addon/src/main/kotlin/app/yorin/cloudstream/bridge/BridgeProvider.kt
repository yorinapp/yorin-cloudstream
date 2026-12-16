package app.yorin.cloudstream.bridge

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import app.yorin.cloudstream.BuildConfig

/**
 * The handshake of Bridge interface v1: `query(content://<authority>/handshake)` returns one row with
 * `port`, `token`, `apiVersion`, `versionName`. The manifest guards it with the signature permission
 * (relaxed in debug builds only, so `adb shell content query` can read it).
 */
class BridgeProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        if (uri.pathSegments.firstOrNull() != "handshake") return null
        val context = context ?: return null
        val port = BridgeRuntime.ensureStarted(context)
        return MatrixCursor(arrayOf("port", "token", "apiVersion", "versionName"), 1).apply {
            addRow(arrayOf<Any>(port, BridgeRuntime.token, API_VERSION, BuildConfig.VERSION_NAME))
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    private companion object {
        const val API_VERSION = 1
    }
}
