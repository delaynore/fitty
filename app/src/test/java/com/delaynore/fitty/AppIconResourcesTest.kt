package com.delaynore.fitty

import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppIconResourcesTest {
    @Test
    fun adaptiveLauncherIconsResolveWithMonochromeLayer() {
        val context = ApplicationProvider.getApplicationContext<FittyApplication>()
        val launcher = ContextCompat.getDrawable(context, R.mipmap.ic_launcher) as AdaptiveIconDrawable
        val roundLauncher = ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round) as AdaptiveIconDrawable
        assertNotNull(launcher.monochrome)
        assertNotNull(roundLauncher.monochrome)
    }
}
