package com.delaynore.fitty.platform

import android.content.Context

internal class DemoModeStore(
    context: Context,
    databaseName: String,
) {
    private val prefs = context.getSharedPreferences(fileName(databaseName), Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = runCatching { prefs.getBoolean(KEY_DEMO_MODE, false) }.getOrDefault(false)
        set(value) {
            prefs.edit().putBoolean(KEY_DEMO_MODE, value).commit()
        }

    companion object {
        private const val KEY_DEMO_MODE = "dev.demoModeEnabled"

        private fun fileName(databaseName: String) = "$databaseName.dev"

        fun clear(context: Context, databaseName: String) {
            context.deleteSharedPreferences(fileName(databaseName))
        }
    }
}
