package com.delaynore.fitty.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

internal fun openWebLink(context: Context, url: String): Boolean =
    launchExternalIntent(context, Intent(Intent.ACTION_VIEW, url.toUri()))

private fun launchExternalIntent(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
