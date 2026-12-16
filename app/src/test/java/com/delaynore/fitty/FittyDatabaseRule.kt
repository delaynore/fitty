package com.delaynore.fitty

import androidx.test.core.app.ApplicationProvider
import org.junit.rules.ExternalResource

// Wrap the Compose rule so the activity and its Room collectors stop before database cleanup.
class FittyDatabaseRule : ExternalResource() {
    override fun after() {
        ApplicationProvider.getApplicationContext<FittyApplication>().deleteDatabase()
    }
}
