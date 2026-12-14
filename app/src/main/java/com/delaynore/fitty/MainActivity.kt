package com.delaynore.fitty

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.delaynore.fitty.navigation.FittyNavigation
import com.delaynore.fitty.navigation.WorkoutDeepLink
import com.delaynore.fitty.platform.workout.EXTRA_EXERCISE_ID
import com.delaynore.fitty.platform.workout.EXTRA_WORKOUT_ID
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer
    private val deepLink = MutableStateFlow<WorkoutDeepLink?>(null)
    private var switchingDemoMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemBar = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = systemBar, navigationBarStyle = systemBar)

        val fitty = application as FittyApplication
        container = fitty.appContainer(savedStateRegistry.consumeRestoredStateForKey(FITTY_SESSION_STATE))
        savedStateRegistry.registerSavedStateProvider(FITTY_SESSION_STATE, container::saveState)
        handleDeepLinkIntent(intent)
        setContent {
            FittyTheme {
                val pendingLink = deepLink.collectAsStateWithLifecycle().value
                Surface(color = MaterialTheme.colorScheme.background) {
                    FittyNavigation(
                        container = container,
                        deepLink = pendingLink,
                        onConsumeDeepLink = { consumed ->
                            if (deepLink.value == consumed) deepLink.value = null
                        },
                        demoModeEnabled = fitty.isDemoModeEnabled,
                        onToggleDemoMode = { enabled ->
                            if (!switchingDemoMode) {
                                switchingDemoMode = true
                                lifecycleScope.launch {
                                    try {
                                        fitty.setDemoModeEnabled(enabled)
                                        recreate()
                                    } finally {
                                        switchingDemoMode = false
                                    }
                                }
                            }
                        },
                        onResetDemoData = {
                            if (!switchingDemoMode) {
                                switchingDemoMode = true
                                lifecycleScope.launch {
                                    try {
                                        fitty.resetDemoData()
                                        recreate()
                                    } finally {
                                        switchingDemoMode = false
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val workoutId = intent?.getLongExtra(EXTRA_WORKOUT_ID, -1L)?.takeIf { it > 0L } ?: return
        val exerciseId = intent.getLongExtra(EXTRA_EXERCISE_ID, -1L).takeIf { it > 0L }
        deepLink.value = WorkoutDeepLink(workoutId = workoutId, exerciseId = exerciseId)
    }

    override fun onDestroy() {
        if (isFinishing) container.activeWorkout.resetScreenState()
        super.onDestroy()
    }
}

private const val FITTY_SESSION_STATE = "fittySessionState"
