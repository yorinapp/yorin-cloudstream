// Derived from recloudstream/cloudstream (GPL-3.0), commit 2c2029a1a7, app/src/main/java/com/lagradost/cloudstream3/plugins/Plugin.kt
// registerVideoClickAction is dropped: the server has no player and no VideoClickAction UI. Same as in the Android add-on.
package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources

abstract class Plugin : BasePlugin() {
    /**
     * Called when your Plugin is loaded
     * @param context Context
     */
    @Throws(Throwable::class)
    open fun load(context: Context) {
        // If not overridden by an extension then try the cross-platform load()
        load()
    }

    /**
     * This will contain your resources if you specified requiresResources in gradle
     */
    var resources: Resources? = null

    /**
     * This will add a button in the settings allowing you to add custom settings
     */
    var openSettings: ((context: Context) -> Unit)? = null

    companion object {
        /**
         * The Compose compiler's stability flag, which CloudStream's app has on this class. Plugins built with the
         * Compose compiler read it in their static initialiser (`Plugin.$stable`), and fail with NoSuchFieldError
         * without it.
         */
        @JvmField
        @Suppress("ObjectPropertyName", "ktlint:standard:property-naming")
        val `$stable`: Int = 0
    }
}
