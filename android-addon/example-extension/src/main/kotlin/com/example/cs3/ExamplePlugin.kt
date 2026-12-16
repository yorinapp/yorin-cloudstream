package com.example.cs3

import android.app.AlertDialog
import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class ExamplePlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(ExampleProvider())

        // Extensions can have a settings screen; CloudStream calls this from its settings page.
        openSettings = { ctx ->
            AlertDialog.Builder(ctx)
                .setTitle("Example extension")
                .setMessage("This fictional extension has no real settings.")
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }
}
