package com.delaynore.fitty

import android.app.ActivityManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.delaynore.fitty.navigation.FittyNavigation
import com.delaynore.fitty.navigation.WorkoutDeepLink
import com.delaynore.fitty.platform.workout.EXTRA_EXERCISE_ID
import com.delaynore.fitty.platform.workout.EXTRA_WORKOUT_ID
import com.delaynore.fitty.ui.consent.ConsentRequiredScreen
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val fitty get() = application as FittyApplication
    private var container: AppContainer? = null
    private val deepLink = MutableStateFlow<WorkoutDeepLink?>(null)
    private var switchingDemoMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemBar = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = systemBar, navigationBarStyle = systemBar)

        val restoredState = savedStateRegistry.consumeRestoredStateForKey(FITTY_SESSION_STATE)
            .takeIf { fitty.consentAccess.canUseFitty.value }
        savedStateRegistry.registerSavedStateProvider(FITTY_SESSION_STATE) {
            container?.saveState() ?: Bundle()
        }
        handleLaunchIntent(intent)
        setContent {
            FittyTheme {
                val canUseFitty = fitty.consentAccess.canUseFitty.collectAsStateWithLifecycle().value
                Surface(color = MaterialTheme.colorScheme.background) {
                    if (canUseFitty) {
                        val appContainer = remember {
                            fitty.appContainer(restoredState).also { container = it }
                        }
                        val pendingLink = deepLink.collectAsStateWithLifecycle().value
                        key(fitty.consentAccess.requiredRevisions) {
                            FittyNavigation(
                                container = appContainer,
                                deepLink = pendingLink,
                                onConsumeDeepLink = { consumed ->
                                    if (deepLink.value == consumed) deepLink.value = null
                                },
                                demoModeEnabled = fitty.isDemoModeEnabled,
                                onToggleDemoMode = { enabled ->
                                    restartAfterDemoChange { fitty.setDemoModeEnabled(enabled) }
                                },
                                onEraseLocalData = ::eraseLocalData,
                                onResetDemoData = {
                                    restartAfterDemoChange { fitty.resetDemoData() }
                                },
                                muscleMapPreviewViewport = fitty.muscleMapPreviewViewport,
                                muscleMapInteractiveViewport = fitty.muscleMapInteractiveViewport,
                            )
                        }
                    } else {
                        key(fitty.consentAccess.currentRevisions) {
                            ConsentRequiredScreen(access = fitty.consentAccess, onExit = ::finishAndRemoveTask)
                        }
                    }
                }
            }
        }
    }

    private fun eraseLocalData() {
        val manager = getSystemService(ActivityManager::class.java)
        if (manager?.clearApplicationUserData() == true) {
            fitty.setTimerSignals.cancelAll()
            finishAndRemoveTask()
        } else {
            Toast.makeText(this, "Не удалось удалить данные. Попробуй ещё раз.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (!fitty.consentAccess.canUseFitty.value) {
            setIntent(intent?.let {
                Intent(it).apply {
                    removeExtra(EXTRA_WORKOUT_ID)
                    removeExtra(EXTRA_EXERCISE_ID)
                }
            })
            return
        }
        setIntent(intent)
        val workoutId = intent?.getLongExtra(EXTRA_WORKOUT_ID, -1L)?.takeIf { it > 0L } ?: return
        val exerciseId = intent.getLongExtra(EXTRA_EXERCISE_ID, -1L).takeIf { it > 0L }
        deepLink.value = WorkoutDeepLink(workoutId = workoutId, exerciseId = exerciseId)
    }

    private fun restartAfterDemoChange(action: suspend () -> Unit) {
        if (switchingDemoMode) return
        switchingDemoMode = true
        lifecycleScope.launch {
            try {
                action()
                val restart = Intent(this@MainActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                finish()
                startActivity(restart)
            } finally {
                switchingDemoMode = false
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) container?.activeWorkout?.resetScreenState()
        super.onDestroy()
    }
}

private const val FITTY_SESSION_STATE = "fittySessionState"
