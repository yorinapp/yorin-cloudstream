package app.yorin.extensionhost

/** What the host tells extensions about itself (`AppInfo`) and sends by default. */
object HostInfo {
    const val VERSION_CODE = 1
    const val VERSION_NAME = "0.1.0"

    /** Mihon's default user agent (`NetworkPreferences.defaultUserAgent`). */
    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36"
}
