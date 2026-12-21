package com.delaynore.fitty

import androidx.compose.foundation.layout.Box
import com.delaynore.fitty.ui.analytics.InteractiveMuscleMapViewportSlot
import com.delaynore.fitty.ui.analytics.MuscleMapViewportSlot
import kotlinx.coroutines.runBlocking

open class ConsentedTestApplication : FittyApplication() {
    override val muscleMapPreviewViewport: MuscleMapViewportSlot = { _, _, modifier ->
        Box(modifier = modifier)
    }

    override val muscleMapInteractiveViewport: InteractiveMuscleMapViewportSlot =
        { _, _, _, _, _, modifier ->
            Box(modifier = modifier)
        }

    override fun onCreate() {
        super.onCreate()
        runBlocking { check(consentAccess.acceptCurrent()) }
    }
}
