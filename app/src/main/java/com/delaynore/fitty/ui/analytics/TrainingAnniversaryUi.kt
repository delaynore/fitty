package com.delaynore.fitty.ui.analytics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.AchievementCelebrationStore
import com.delaynore.fitty.domain.TrainingAnniversary
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.formatHistoryGroupedNumber
import com.delaynore.fitty.domain.formatHistoryShortMonth
import com.delaynore.fitty.domain.selectPendingTrainingAnniversary
import com.delaynore.fitty.platform.workout.isSystemAnimationEnabled
import com.delaynore.fitty.platform.workout.triggerAchievementVibration
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal data class TrainingAnniversaryUiState(
    val pendingAnniversary: TrainingAnniversary? = null,
    val celebrateAchievements: Boolean = true,
)

internal class TrainingAnniversaryViewModel(
    workouts: WorkoutsRepository,
    private val celebrationStore: AchievementCelebrationStore,
    preferencesStore: WorkoutPreferencesStore,
    private val today: () -> LocalDate = LocalDate::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    val uiState: StateFlow<TrainingAnniversaryUiState> = combine(
        workouts.completedWorkouts,
        celebrationStore.markers,
        preferencesStore.preferences,
    ) { completed, markers, prefs ->
        val pending = selectPendingTrainingAnniversary(
            completedSessions = completed,
            markers = markers,
            oneRmFormula = prefs.oneRmFormula,
            today = today(),
            zoneId = zoneId(),
        )
        TrainingAnniversaryUiState(
            pendingAnniversary = pending,
            celebrateAchievements = prefs.celebrateAchievements,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = TrainingAnniversaryUiState(
            celebrateAchievements = preferencesStore.preferences.value.celebrateAchievements,
        ),
    )

    private val _presentedAnniversary = MutableStateFlow<TrainingAnniversary?>(null)
    val presentedAnniversary: StateFlow<TrainingAnniversary?> = _presentedAnniversary.asStateFlow()

    fun presentIfPending() {
        if (_presentedAnniversary.value != null) return
        val candidate = uiState.value.pendingAnniversary ?: return
        if (candidate.yearNumber in celebrationStore.markers.value.shownAnniversaryYears) return
        _presentedAnniversary.value = candidate
        // Mark all elapsed years up to the shown anniversary so reopening never stacks earlier ones.
        for (year in 1..candidate.yearNumber) {
            celebrationStore.markAnniversaryShown(year)
        }
    }

    fun dismiss() {
        _presentedAnniversary.value = null
    }
}

@Composable
internal fun TrainingAnniversaryEffect(
    viewModel: TrainingAnniversaryViewModel,
    workouts: WorkoutsRepository,
    homeVisible: Boolean,
    blockedByAnotherSheet: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val presented by viewModel.presentedAnniversary.collectAsStateWithLifecycle()
    val workoutIdle = remember(workouts) {
        workouts.inProgressWorkout.map { it == null }.distinctUntilChanged()
    }
    val canShow by workoutIdle.collectAsStateWithLifecycle(initialValue = false)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val readyToPresent = homeVisible && canShow && !blockedByAnotherSheet && lifecycleState == Lifecycle.State.RESUMED

    LaunchedEffect(readyToPresent, state.pendingAnniversary, presented, viewModel) {
        if (readyToPresent && presented == null && state.pendingAnniversary != null) {
            viewModel.presentIfPending()
        }
    }

    val anniversary = presented ?: return
    TrainingAnniversarySheet(
        anniversary = anniversary,
        celebrateAchievements = state.celebrateAchievements,
        onDismiss = viewModel::dismiss,
    )
}

@Composable
internal fun TrainingAnniversarySheet(
    anniversary: TrainingAnniversary,
    celebrateAchievements: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val systemAnimationsEnabled = remember(context) { isSystemAnimationEnabled(context) }
    val animationsEnabled = celebrateAchievements && systemAnimationsEnabled
    val trophyScale = remember(anniversary.yearNumber) { Animatable(1f) }
    val festiveProgress = remember(anniversary.yearNumber) { Animatable(0f) }

    LaunchedEffect(anniversary.yearNumber, animationsEnabled) {
        if (!animationsEnabled) {
            trophyScale.snapTo(1f)
            festiveProgress.snapTo(0f)
            return@LaunchedEffect
        }
        triggerAchievementVibration(context)
        festiveProgress.snapTo(0f)
        trophyScale.snapTo(0.65f)
        trophyScale.animateTo(
            targetValue = 1.2f,
            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        )
        trophyScale.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing),
        )
        festiveProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1_100, easing = LinearEasing),
        )
    }

    val confettiColors = listOf(
        FittyTheme.colors.amber,
        MaterialTheme.colorScheme.primary,
        FittyTheme.colors.loadLight,
        FittyTheme.colors.loadEase,
    )

    FittyModalSheet(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("anniversary-sheet")
                .clip(MaterialTheme.shapes.extraLarge)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FittyTheme.colors.amberContainer,
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ),
                ),
        ) {
            if (animationsEnabled) {
                AnniversaryFestiveOverlay(
                    progress = festiveProgress.value,
                    colors = confettiColors,
                    modifier = Modifier
                        .matchParentSize()
                        .testTag("anniversary-celebration-festive"),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    color = FittyTheme.colors.amberContainer,
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, FittyTheme.colors.amberBorder),
                    modifier = Modifier
                        .size(64.dp)
                        .graphicsLayer {
                            scaleX = trophyScale.value
                            scaleY = trophyScale.value
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.amber) {
                            FittyGlyph(icon = FittyIcon.Trophy, size = 30.dp)
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(FittyTheme.colors.amberContainer)
                            .border(1.dp, FittyTheme.colors.amberBorder, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "ГОДОВЩИНА",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                            ),
                            color = FittyTheme.colors.amber,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(
                        text = formatAnniversaryTitle(anniversary.yearNumber),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "${anniversary.periodStartDate.dayOfMonth} ${formatHistoryShortMonth(anniversary.periodStartDate.month)} ${anniversary.periodStartDate.year} — ${anniversary.periodEndDate.dayOfMonth} ${formatHistoryShortMonth(anniversary.periodEndDate.month)} ${anniversary.periodEndDate.year}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnniversaryStatTile(
                        value = anniversary.completedWorkoutsCount.toString(),
                        unit = null,
                        label = formatAnniversaryWorkoutsUnit(anniversary.completedWorkoutsCount),
                        accentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("anniversary-stat-workouts"),
                    )
                    AnniversaryStatTile(
                        value = formatHistoryGroupedNumber(anniversary.externalTonnageKg),
                        unit = "кг",
                        label = "тоннаж",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("anniversary-stat-tonnage"),
                    )
                    AnniversaryStatTile(
                        value = anniversary.personalRecordCount.toString(),
                        unit = null,
                        label = formatAnniversaryRecordsUnit(anniversary.personalRecordCount),
                        accentColor = FittyTheme.colors.amber,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("anniversary-stat-prs"),
                    )
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("anniversary-dismiss-button"),
                ) {
                    Text("Готово")
                }
            }
        }
    }
}

@Composable
private fun AnniversaryStatTile(
    value: String,
    unit: String?,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FittyTheme.colors.surfaceHairline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            FittyMetricText(
                value = value,
                unit = unit,
                valueStyle = FittyTheme.typography.metric.copy(fontSize = 22.sp, lineHeight = 24.sp),
                unitStyle = MaterialTheme.typography.labelSmall,
                color = accentColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = FittyTheme.colors.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AnniversaryFestiveOverlay(
    progress: Float,
    colors: List<Color>,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val alpha = (1f - progress * 0.85f).coerceIn(0f, 1f)
        val center = Offset(x = size.width * 0.5f, y = 52.dp.toPx())
        val maxRadius = size.width * 0.56f
        val particleCount = 24
        for (i in 0 until particleCount) {
            val angle = (2.0 * PI * i) / particleCount - PI / 2.0
            val ringFactor = 0.3f + (i % 3) * 0.28f
            val distance = maxRadius * progress * ringFactor
            val px = center.x + (cos(angle) * distance).toFloat()
            val py = center.y + (sin(angle) * distance * 0.7f).toFloat() + (progress * progress * 28.dp.toPx())
            val radius = (2.5f + (i % 3) * 1.4f).dp.toPx() * (1f - progress * 0.35f)
            drawCircle(
                color = colors[i % colors.size].copy(alpha = alpha * 0.78f),
                radius = radius,
                center = Offset(px, py),
            )
        }
    }
}
