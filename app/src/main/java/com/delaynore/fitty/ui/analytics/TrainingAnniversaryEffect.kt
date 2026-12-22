package com.delaynore.fitty.ui.analytics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.AchievementCelebrationMarkersStore
import com.delaynore.fitty.domain.TrainingAnniversary
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.calculateTrainingAnniversaries
import com.delaynore.fitty.domain.formatAchievementDate
import com.delaynore.fitty.domain.formatAnniversaryTitle
import com.delaynore.fitty.domain.formatAnniversaryTonnage
import com.delaynore.fitty.domain.selectPendingTrainingAnniversary
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FittySheetContent
import com.delaynore.fitty.ui.theme.FittyTheme
import com.delaynore.fitty.ui.workout.areSystemAnimationsEnabled
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

internal data class TrainingAnniversaryDisplay(
    val anniversary: TrainingAnniversary,
    val yearsToMarkShown: Set<Int>,
    val celebrationEnabled: Boolean,
    val zoneId: ZoneId,
)

internal class TrainingAnniversaryViewModel(
    workouts: WorkoutsRepository,
    private val markersStore: AchievementCelebrationMarkersStore,
    preferencesStore: WorkoutPreferencesStore,
    private val today: () -> LocalDate = LocalDate::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    private val pendingState = MutableStateFlow<TrainingAnniversaryDisplay?>(null)
    val pendingAnniversary: StateFlow<TrainingAnniversaryDisplay?> = pendingState.asStateFlow()

    private var shownLockYear: Int? = null

    init {
        viewModelScope.launch {
            combine(
                workouts.completedWorkouts,
                markersStore.shownAnniversaryYears,
                preferencesStore.preferences
                    .map { it.oneRmFormula to it.celebrateAchievementsEnabled }
                    .distinctUntilChanged(),
            ) { completed, shownYears, (formula, celebrateEnabled) ->
                markersStore.ensureHistoryCutoffInitialized(completed)
                val currentZone = zoneId()
                val anniversaries = calculateTrainingAnniversaries(
                    completed = completed,
                    oneRmFormula = formula,
                    today = today(),
                    zoneId = currentZone,
                )
                val pending = selectPendingTrainingAnniversary(
                    anniversaries = anniversaries,
                    cutoff = markersStore.historyCutoff.value,
                    shownYears = shownYears,
                    zoneId = currentZone,
                )
                pending?.let {
                    TrainingAnniversaryDisplay(
                        anniversary = it.anniversary,
                        yearsToMarkShown = it.yearsToMarkShown,
                        celebrationEnabled = celebrateEnabled,
                        zoneId = currentZone,
                    )
                }
            }.collect { candidate ->
                val current = pendingState.value
                if (current != null && shownLockYear == current.anniversary.year) {
                    // Keep the already-opened sheet visible until the user dismisses it.
                    return@collect
                }
                pendingState.value = candidate
            }
        }
    }

    fun markShown() {
        val current = pendingState.value ?: return
        shownLockYear = current.anniversary.year
        current.yearsToMarkShown.forEach(markersStore::markAnniversaryShown)
    }

    fun dismiss() {
        shownLockYear = null
        pendingState.value = null
    }
}

@Composable
internal fun TrainingAnniversaryEffect(
    viewModel: TrainingAnniversaryViewModel,
    workouts: WorkoutsRepository,
    homeVisible: Boolean,
    suppressed: Boolean = false,
) {
    val pending by viewModel.pendingAnniversary.collectAsStateWithLifecycle()
    val display = pending ?: return
    val workoutIdle = remember(workouts) {
        workouts.inProgressWorkout.map { it == null }.distinctUntilChanged()
    }
    val canShow by workoutIdle.collectAsStateWithLifecycle(initialValue = false)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    if (!homeVisible || !canShow || suppressed || lifecycleState != Lifecycle.State.RESUMED) return

    val context = LocalContext.current
    val animationsAllowed = remember(context) { areSystemAnimationsEnabled(context) }
    val shouldAnimate = display.celebrationEnabled && animationsAllowed
    val anniversary = display.anniversary

    var animationPlayed by rememberSaveable(anniversary.year) { mutableStateOf(false) }
    val badgeScale = remember { Animatable(1f) }
    val cardScale = remember { Animatable(1f) }

    FittyModalSheet(onDismissRequest = viewModel::dismiss) {
        LaunchedEffect(viewModel, anniversary.year) {
            viewModel.markShown()
        }
        LaunchedEffect(shouldAnimate, anniversary.year) {
            if (!shouldAnimate || animationPlayed) return@LaunchedEffect
            animationPlayed = true
            cardScale.snapTo(0.95f)
            badgeScale.snapTo(0.75f)
            cardScale.animateTo(1.02f, animationSpec = tween(220, easing = FastOutSlowInEasing))
            badgeScale.animateTo(1.28f, animationSpec = tween(200, easing = FastOutSlowInEasing))
            cardScale.animateTo(1f, animationSpec = tween(200, easing = FastOutSlowInEasing))
            badgeScale.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        }

        FittySheetContent(
            title = formatAnniversaryTitle(anniversary.year),
            modifier = Modifier.testTag("training-anniversary-sheet"),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = cardScale.value
                        scaleY = cardScale.value
                    },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FittyTheme.colors.prGoldBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    FittyTheme.colors.prGoldContainer,
                                    MaterialTheme.colorScheme.surface,
                                ),
                            ),
                        )
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .graphicsLayer {
                                scaleX = badgeScale.value
                                scaleY = badgeScale.value
                            }
                            .clip(CircleShape)
                            .background(FittyTheme.colors.prGoldContainer)
                            .testTag("training-anniversary-trophy"),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.prGold) {
                            FittyGlyph(FittyIcon.Trophy, size = 30.dp)
                        }
                    }

                    Text(
                        text = "${formatAchievementDate(anniversary.periodStartDate.atStartOfDay(display.zoneId).toInstant().toEpochMilli(), display.zoneId)} – " +
                            formatAchievementDate(anniversary.periodEndDate.atStartOfDay(display.zoneId).toInstant().toEpochMilli(), display.zoneId),
                        style = MaterialTheme.typography.bodySmall,
                        color = FittyTheme.colors.textDim,
                        textAlign = TextAlign.Center,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnniversaryStatCell(
                            label = "Тренировок",
                            value = anniversary.completedWorkoutsCount.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        AnniversaryStatCell(
                            label = "Тоннаж",
                            value = formatAnniversaryTonnage(anniversary.externalTonnageKg),
                            modifier = Modifier.weight(1f),
                        )
                        AnniversaryStatCell(
                            label = "Рекордов",
                            value = anniversary.personalRecordCount.toString(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Button(
                onClick = viewModel::dismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("training-anniversary-dismiss"),
            ) {
                Text("Отлично")
            }
        }
    }
}

@Composable
private fun AnniversaryStatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = FittyTheme.typography.metric.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = FittyTheme.colors.prGold,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = FittyTheme.colors.textDim,
                maxLines = 1,
            )
        }
    }
}
