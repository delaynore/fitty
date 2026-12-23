package com.delaynore.fitty.navigation

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.delaynore.fitty.AppContainer
import com.delaynore.fitty.data.documents.LegalDocument
import com.delaynore.fitty.data.documents.LicenseNotice
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.updates.currentUpdateChannel
import com.delaynore.fitty.domain.DayReplacePreview
import com.delaynore.fitty.domain.HistoryViewMode
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.domain.resolveEffectiveVariantId
import com.delaynore.fitty.platform.elapsedRealtime
import com.delaynore.fitty.ui.BottomBarContentPadding
import com.delaynore.fitty.ui.BottomTabIcon
import com.delaynore.fitty.ui.BottomTabItem
import com.delaynore.fitty.ui.FittyBottomBar
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.analytics.AchievementsScreen
import com.delaynore.fitty.ui.analytics.AchievementsViewModel
import com.delaynore.fitty.ui.analytics.AnalyticsScreen
import com.delaynore.fitty.ui.analytics.AnalyticsViewModel
import com.delaynore.fitty.ui.analytics.TrainingAnniversaryEffect
import com.delaynore.fitty.ui.analytics.TrainingAnniversaryViewModel
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.ui.analytics.InteractiveMuscleMapViewportSlot
import com.delaynore.fitty.ui.analytics.MuscleMapScreen
import com.delaynore.fitty.ui.analytics.MuscleMapViewport
import com.delaynore.fitty.ui.analytics.MuscleMapViewportSlot
import com.delaynore.fitty.ui.analytics.WeeklyBalanceScreen
import com.delaynore.fitty.ui.analytics.WeeklyFactsScreen
import com.delaynore.fitty.ui.documents.OfflineLegalDocumentScreen
import com.delaynore.fitty.ui.exercises.ExerciseCardMode
import com.delaynore.fitty.ui.exercises.ExerciseCardScreen
import com.delaynore.fitty.ui.exercises.ExerciseCardViewModel
import com.delaynore.fitty.ui.exercises.ExerciseCatalogMode
import com.delaynore.fitty.ui.exercises.ExerciseCatalogScreen
import com.delaynore.fitty.ui.exercises.ExerciseCatalogViewModel
import com.delaynore.fitty.ui.exercises.ExerciseEditorEvent
import com.delaynore.fitty.ui.exercises.ExerciseEditorScreen
import com.delaynore.fitty.ui.exercises.ExerciseEditorSubmitMode
import com.delaynore.fitty.ui.exercises.ExerciseEditorViewModel
import com.delaynore.fitty.ui.history.HistoryScreen
import com.delaynore.fitty.ui.history.HistoryViewModel
import com.delaynore.fitty.ui.history.WorkoutDetailsScreen
import com.delaynore.fitty.ui.history.WorkoutDetailsViewModel
import com.delaynore.fitty.ui.home.HomeScreen
import com.delaynore.fitty.ui.home.HomeViewModel
import com.delaynore.fitty.ui.measurements.ArchivedBodyMetricsScreen
import com.delaynore.fitty.ui.measurements.ArchivedBodyMetricsViewModel
import com.delaynore.fitty.ui.measurements.BodyMeasurementsScreen
import com.delaynore.fitty.ui.measurements.BodyMeasurementsViewModel
import com.delaynore.fitty.ui.measurements.BodyMetricChartScreen
import com.delaynore.fitty.ui.measurements.BodyMetricChartViewModel
import com.delaynore.fitty.ui.measurements.MeasurementEntryEditorScreen
import com.delaynore.fitty.ui.measurements.MeasurementEntryEditorViewModel
import com.delaynore.fitty.ui.measurements.MeasurementHistoryScreen
import com.delaynore.fitty.ui.measurements.MeasurementHistoryViewModel
import com.delaynore.fitty.ui.programs.ProgramEditorScreen
import com.delaynore.fitty.ui.programs.ProgramEditorViewModel
import com.delaynore.fitty.ui.programs.ProgramsScreen
import com.delaynore.fitty.ui.programs.ProgramsViewModel
import com.delaynore.fitty.ui.programs.TrainingDayEditorScreen
import com.delaynore.fitty.ui.settings.AppLicensesScreen
import com.delaynore.fitty.ui.settings.DeveloperMenuScreen
import com.delaynore.fitty.ui.settings.LicenseNoticeScreen
import com.delaynore.fitty.ui.settings.PostUpdateNotesEffect
import com.delaynore.fitty.ui.settings.PostUpdateNotesViewModel
import com.delaynore.fitty.ui.settings.ReleaseHistoryScreen
import com.delaynore.fitty.ui.settings.ReleaseHistoryViewModel
import com.delaynore.fitty.ui.settings.AboutAppScreen
import com.delaynore.fitty.ui.settings.DataManagementScreen
import com.delaynore.fitty.ui.settings.SettingsScreen
import com.delaynore.fitty.ui.settings.SettingsViewModel
import com.delaynore.fitty.ui.settings.UpdateInstallerEffect
import com.delaynore.fitty.ui.workout.WorkoutScreen
import com.delaynore.fitty.ui.workout.WorkoutSummaryScreen
import com.delaynore.fitty.ui.workout.WorkoutSummaryViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

internal enum class RootTab { Home, History, Analytics, Settings }

// SavedState serialization looks up NavKey serializers and object instances reflectively on the JVM.
@Serializable internal data object HomeRoute : NavKey
@Serializable internal data object AchievementsRoute : NavKey
@Serializable internal data class MuscleMapRoute(
    val preselectedZone: MuscleMapZone? = null,
) : NavKey
@Serializable internal data object WeeklyBalanceRoute : NavKey
@Serializable internal data object WeeklyFactsRoute : NavKey
@Serializable internal data object ProgramsRoute : NavKey
@Serializable internal data class ProgramEditorRoute(val programId: Long? = null) : NavKey
@Serializable internal data class DayEditorRoute(val dayId: Long) : NavKey
private const val DAY_EDITOR_SLIDE_DURATION_MILLIS = 360
private object ProgramEditorTransitionKey : NavMetadataKey<Boolean>
@Serializable internal data class PickExerciseRoute(val dayId: Long, val replaceId: Long? = null) : NavKey
@Serializable internal data class PickExerciseCardRoute(
    val dayId: Long,
    val replaceId: Long?,
    val exerciseId: String,
    val allowedVariantIds: List<String> = emptyList(),
) : NavKey
@Serializable internal data class CreateExerciseRoute(val dayId: Long, val name: String, val replaceId: Long?) : NavKey
@Serializable internal data class WorkoutRoute(val workoutId: Long) : NavKey
@Serializable internal data class WorkoutSummaryRoute(val workoutId: Long) : NavKey
@Serializable internal data class WorkoutReplaceRoute(val workoutId: Long, val exerciseId: Long) : NavKey
@Serializable internal data class WorkoutReplaceCardRoute(
    val workoutId: Long,
    val exerciseId: Long,
    val catalogExerciseId: String,
    val allowedVariantIds: List<String> = emptyList(),
) : NavKey
@Serializable internal data class WorkoutDetailsRoute(val workoutId: Long) : NavKey
@Serializable internal data object BrowseCatalogRoute : NavKey
@Serializable internal data object BodyMeasurementsRoute : NavKey
@Serializable internal data class BodyMetricChartRoute(val metricId: String) : NavKey
@Serializable internal data class MeasurementHistoryRoute(val metricId: String? = null) : NavKey
@Serializable internal data class MeasurementEntryEditorRoute(val entryId: Long) : NavKey
@Serializable internal data object ArchivedBodyMetricsRoute : NavKey
@Serializable internal data object DataManagementRoute : NavKey
@Serializable internal data object AboutAppRoute : NavKey
@Serializable internal data class ReleaseHistoryRoute(val refreshOnOpen: Boolean = false) : NavKey
@Serializable internal data class LegalDocumentRoute(val document: String, val visitId: Int = 0) : NavKey
@Serializable internal data object AppLicensesRoute : NavKey
@Serializable internal data object DeveloperMenuRoute : NavKey
@Serializable internal data class LicenseNoticeRoute(val notice: String) : NavKey
@Serializable internal data class CreateCatalogExerciseRoute(val name: String = "") : NavKey
@Serializable internal data class ExerciseCardRoute(
    val exerciseId: String,
    val allowedVariantIds: List<String> = emptyList(),
) : NavKey
@Serializable internal data class EditExerciseRoute(val exerciseId: String) : NavKey

private data class BottomTab(
    val item: BottomTabItem,
    val scrollState: ScrollableState,
    val scrollToTop: suspend () -> Unit,
)

internal data class WorkoutDeepLink(
    val workoutId: Long,
    val exerciseId: Long? = null,
)

private class ProgramEditorStoreHolder : ViewModel(), ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()

    fun clearSession() {
        viewModelStore.clear()
    }

    override fun onCleared() {
        viewModelStore.clear()
    }
}

@Composable
internal fun FittyNavigation(
    container: AppContainer,
    deepLink: WorkoutDeepLink? = null,
    onConsumeDeepLink: (WorkoutDeepLink) -> Unit = {},
    demoModeEnabled: Boolean = false,
    onToggleDemoMode: (Boolean) -> Unit = {},
    onResetDemoData: () -> Unit = {},
    onEraseLocalData: () -> Unit = {},
    muscleMapPreviewViewport: MuscleMapViewportSlot = { zoneLoads, facing, modifier ->
        MuscleMapViewport(zoneLoads = zoneLoads, facing = facing, modifier = modifier)
    },
    muscleMapInteractiveViewport: InteractiveMuscleMapViewportSlot = { zoneLoads, facing, cameraState, selectedZone, onNodePicked, modifier ->
        MuscleMapViewport(
            zoneLoads = zoneLoads,
            facing = facing,
            modifier = modifier,
            cameraState = cameraState,
            selectedZone = selectedZone,
            onNodePicked = onNodePicked,
        )
    },
) {
    val backStack = rememberNavBackStack(HomeRoute)
    val currentRoute = backStack.lastOrNull()
    val onRoot = currentRoute == HomeRoute
    var selectedTab by rememberSaveable { mutableStateOf(RootTab.Home) }
    val back: () -> Unit = { backStack.popBack() }

    val programEditorStore = viewModel { ProgramEditorStoreHolder() }
    var programEditorOpened by rememberSaveable { mutableStateOf(false) }
    val hasProgramEditor = backStack.any { it is ProgramEditorRoute }
    LaunchedEffect(hasProgramEditor) {
        if (!hasProgramEditor) {
            programEditorStore.clearSession()
            programEditorOpened = false
        }
    }

    val homeScroll = rememberScrollState()
    val historyListState = rememberLazyListState()
    val historyCalendarListState = rememberLazyListState()
    val analyticsScroll = rememberScrollState()
    val settingsScroll = rememberScrollState()
    val workoutPreferences by container.workoutPreferences.preferences.collectAsStateWithLifecycle()
    val activeHistoryScrollState = if (workoutPreferences.historyViewMode == HistoryViewMode.CALENDAR) {
        historyCalendarListState
    } else {
        historyListState
    }
    val bottomTabs = remember(homeScroll, activeHistoryScrollState, analyticsScroll, settingsScroll) {
        listOf(
            BottomTab(BottomTabItem("Главная", BottomTabIcon.Home), homeScroll) {
                homeScroll.animateScrollTo(0)
            },
            BottomTab(BottomTabItem("История", BottomTabIcon.History), activeHistoryScrollState) {
                activeHistoryScrollState.animateScrollToItem(0)
            },
            BottomTab(BottomTabItem("Аналитика", BottomTabIcon.Analytics), analyticsScroll) {
                analyticsScroll.animateScrollTo(0)
            },
            BottomTab(BottomTabItem("Настройки", BottomTabIcon.Settings), settingsScroll) {
                settingsScroll.animateScrollTo(0)
            },
        )
    }
    val aboutVisible = backStack.lastOrNull() == AboutAppRoute
    UpdateInstallerEffect(container.updates, container.updateInstaller) { aboutVisible }
    val homeVisible = onRoot && selectedTab == RootTab.Home && deepLink == null
    val postUpdateNotes = viewModel {
        PostUpdateNotesViewModel(container.postUpdateNotes, container.releaseHistory, currentUpdateChannel)
    }
    val postUpdateEntries by postUpdateNotes.entries.collectAsStateWithLifecycle()
    PostUpdateNotesEffect(
        viewModel = postUpdateNotes,
        workouts = container.workouts,
        homeVisible = homeVisible,
        onOpenHistory = { backStack.navigateSingleTop(ReleaseHistoryRoute()) },
    )
    val trainingAnniversary = viewModel {
        TrainingAnniversaryViewModel(
            workouts = container.workouts,
            markersStore = container.achievementMarkers,
            preferencesStore = container.workoutPreferences,
        )
    }
    TrainingAnniversaryEffect(
        viewModel = trainingAnniversary,
        workouts = container.workouts,
        homeVisible = homeVisible,
        suppressed = postUpdateEntries != null,
    )
    LaunchedEffect(container.workouts, container.achievementMarkers) {
        val completed = container.workouts.completedWorkouts.first()
        container.achievementMarkers.ensureHistoryCutoffInitialized(completed)
    }

    val currentOnConsumeDeepLink by rememberUpdatedState(onConsumeDeepLink)
    LaunchedEffect(deepLink) {
        val link = deepLink ?: return@LaunchedEffect
        container.activeWorkout.open(link.workoutId)
        link.exerciseId?.let { container.activeWorkout.focusExerciseById(link.workoutId, it) }
        val alreadyOnWorkout = backStack.lastOrNull() is WorkoutRoute
        if (!alreadyOnWorkout) {
            selectedTab = RootTab.Home
            backStack.popUpTo { it == HomeRoute }
            backStack.navigateSingleTop(WorkoutRoute(link.workoutId))
        }
        currentOnConsumeDeepLink(link)
    }

    val windowPadding = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.ime).asPaddingValues()
    val tabTransition = remember { RootTabTransitionState(selectedTab) }
    val swipe = if (onRoot) {
        val swipeTab = selectedTab
        Modifier.rootTabSwipe(
            tab = swipeTab,
            transition = tabTransition,
            systemGestures = WindowInsets.systemGestures,
            contentPadding = windowPadding,
            layoutDirection = LocalLayoutDirection.current,
            onSelect = {
                if (selectedTab == swipeTab && backStack.lastOrNull() == HomeRoute) {
                    selectedTab = it
                }
            },
        )
    } else {
        Modifier
    }
    Box(
        Modifier.fillMaxSize()
            .then(swipe)
            .imePadding()
            .padding(windowPadding),
    ) {
        NavDisplay(
            backStack = backStack,
            onBack = back,
            modifier = Modifier.fillMaxSize(),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            popTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            predictivePopTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            entryProvider = entryProvider {
                entry<HomeRoute> {
                    val tabState = rememberSaveableStateHolder()
                    RootTabTransition(selectedTab, tabTransition) { tab ->
                        tabState.SaveableStateProvider(tab.name) {
                            when (tab) {
                                RootTab.Home -> {
                                    val home = viewModel {
                                        HomeViewModel(
                                            programs = container.programs,
                                            workouts = container.workouts,
                                            activeWorkout = container.activeWorkout,
                                            preferencesStore = container.workoutPreferences,
                                            onWorkoutCancelled = container.activeWorkout::clear,
                                        )
                                    }
                                    val homeActive = {
                                        selectedTab == RootTab.Home && backStack.lastOrNull() == HomeRoute
                                    }
                                    HomeScreen(
                                        viewModel = home,
                                        onCreateProgram = {
                                            if (selectedTab == tab) backStack.add(ProgramEditorRoute())
                                        },
                                        onPrograms = { if (selectedTab == tab) backStack.add(ProgramsRoute) },
                                        onWorkout = { if (homeActive()) backStack.add(WorkoutRoute(it)) },
                                        scrollState = homeScroll,
                                        bottomContentPadding = BottomBarContentPadding,
                                        canOpenWorkout = homeActive,
                                    )
                                }
                                RootTab.History -> {
                                    val history = viewModel {
                                        HistoryViewModel(container.workouts, container.workoutPreferences, bodyMeasurements = container.bodyMeasurements)
                                    }
                                    HistoryScreen(
                                        viewModel = history,
                                        listState = historyListState,
                                        calendarListState = historyCalendarListState,
                                        bottomContentPadding = BottomBarContentPadding,
                                    ) {
                                        if (selectedTab == tab) backStack.add(WorkoutDetailsRoute(it))
                                    }
                                }
                                RootTab.Analytics -> {
                                    val oneRmFormula = remember(container.workoutPreferences) {
                                        container.workoutPreferences.preferences
                                            .map { it.oneRmFormula }
                                            .distinctUntilChanged()
                                    }
                                    val analytics = viewModel {
                                        AnalyticsViewModel(
                                            workouts = container.workouts,
                                            preferencesStore = container.workoutPreferences,
                                            weekSelection = container.analyticsWeekSelection,
                                            dynamicsHandoff = container.analyticsDynamicsHandoff,
                                            oneRmFormula = oneRmFormula,
                                            bodyMeasurements = container.bodyMeasurements,
                                        )
                                    }
                                    AnalyticsScreen(
                                        viewModel = analytics,
                                        scrollState = analyticsScroll,
                                        bottomContentPadding = BottomBarContentPadding,
                                        onOpenMuscleMap = { zone ->
                                            if (selectedTab == tab) backStack.add(MuscleMapRoute(preselectedZone = zone))
                                        },
                                        onOpenAchievements = {
                                            if (selectedTab == tab) backStack.navigateSingleTop(AchievementsRoute)
                                        },
                                        onOpenWeeklyBalance = {
                                            if (selectedTab == tab) backStack.add(WeeklyBalanceRoute)
                                        },
                                        onOpenWeeklyFacts = {
                                            if (selectedTab == tab) backStack.add(WeeklyFactsRoute)
                                        },
                                        onOpenWorkoutDetails = { workoutId ->
                                            if (selectedTab == tab) backStack.add(WorkoutDetailsRoute(workoutId))
                                        },
                                        onOpenBodyMetricChart = { metricId ->
                                            if (selectedTab == tab) backStack.navigateSingleTop(BodyMetricChartRoute(metricId))
                                        },
                                        onOpenBodyMeasurements = {
                                            if (selectedTab == tab) backStack.navigateSingleTop(BodyMeasurementsRoute)
                                        },
                                        muscleMapViewport = muscleMapPreviewViewport,
                                    )
                                }
                                RootTab.Settings -> {
                                    val settings = viewModel {
                                        SettingsViewModel(
                                            container.workoutPreferences,
                                            container.updates,
                                            container.timerSignalPlayer,
                                        )
                                    }
                                    SettingsScreen(
                                        viewModel = settings,
                                        onBrowseExercises = {
                                            if (selectedTab == tab) backStack.add(BrowseCatalogRoute)
                                        },
                                        onOpenBodyMeasurements = {
                                            if (selectedTab == tab) {
                                                backStack.navigateSingleTop(BodyMeasurementsRoute)
                                            }
                                        },
                                        onOpenData = {
                                            if (selectedTab == tab) {
                                                backStack.navigateSingleTop(DataManagementRoute)
                                            }
                                        },
                                        onOpenAbout = {
                                            if (selectedTab == tab) {
                                                backStack.navigateSingleTop(AboutAppRoute)
                                            }
                                        },
                                        scrollState = settingsScroll,
                                        bottomContentPadding = BottomBarContentPadding,
                                        demoModeEnabled = demoModeEnabled,
                                        onOpenDeveloperMenu = {
                                            if (selectedTab == tab) {
                                                backStack.navigateSingleTop(DeveloperMenuRoute)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                entry<ProgramsRoute> {
                    val programs = viewModel {
                        ProgramsViewModel(container.programs, container.workouts, container.catalog)
                    }
                    ProgramsScreen(
                        viewModel = programs,
                        onBack = back,
                        onCreate = { backStack.add(ProgramEditorRoute()) },
                        onOpenProgram = { backStack.add(ProgramEditorRoute(it)) },
                        onSelected = { backStack.popUpTo { it == HomeRoute } },
                    )
                }
                entry<ProgramEditorRoute>(
                    metadata = metadata { put(ProgramEditorTransitionKey, true) },
                ) {
                    val editor = programEditor(
                        backStack = backStack,
                        storeHolder = programEditorStore,
                        wasOpened = programEditorOpened,
                        onMarkOpened = { programEditorOpened = true },
                        container = container,
                    )
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        ProgramEditorDestination(editor, backStack)
                    }
                }
                entry<DayEditorRoute>(
                    metadata = NavDisplay.transitionSpec {
                        if (initialState.entries.lastOrNull()?.metadata?.get(ProgramEditorTransitionKey) == true) {
                            slideInHorizontally(tween(DAY_EDITOR_SLIDE_DURATION_MILLIS)) { it } togetherWith
                                slideOutHorizontally(tween(DAY_EDITOR_SLIDE_DURATION_MILLIS)) { -it }
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    } + NavDisplay.popTransitionSpec {
                        if (targetState.entries.lastOrNull()?.metadata?.get(ProgramEditorTransitionKey) == true) {
                            slideInHorizontally(tween(DAY_EDITOR_SLIDE_DURATION_MILLIS)) { -it } togetherWith
                                slideOutHorizontally(tween(DAY_EDITOR_SLIDE_DURATION_MILLIS)) { it }
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                ) { route ->
                    val dayId = route.dayId
                    val editor = programEditor(
                        backStack = backStack,
                        storeHolder = programEditorStore,
                        wasOpened = programEditorOpened,
                        onMarkOpened = { programEditorOpened = true },
                        container = container,
                    )
                    TrainingDayEditorScreen(
                        viewModel = editor,
                        dayId = dayId,
                        onMissingDay = { backStack.popUpTo { it is ProgramEditorRoute } },
                        onBack = back,
                        onPickExercise = { replaceId -> backStack.add(PickExerciseRoute(dayId, replaceId)) },
                    )
                }
                entry<PickExerciseRoute> { route ->
                    val (dayId, replaceId) = route
                    val editor = programEditor(
                        backStack = backStack,
                        storeHolder = programEditorStore,
                        wasOpened = programEditorOpened,
                        onMarkOpened = { programEditorOpened = true },
                        container = container,
                    )
                    val editorState by editor.uiState.collectAsStateWithLifecycle()
                    val day = remember(editorState.days, dayId) {
                        editorState.days.find { it.id == dayId }
                    }
                    val replaceSlot = remember(day, replaceId) {
                        replaceId?.let { id -> day?.exercises?.find { it.id == id } }
                    }
                    val inDayExerciseIds = remember(day, replaceId) {
                        day?.exercises
                            ?.filter { replaceId == null || it.id != replaceId }
                            ?.mapNotNull { it.catalogExerciseId }
                            ?.toSet()
                            .orEmpty()
                    }
                    val inDayVariantIds = remember(day, replaceId) {
                        day?.exercises
                            ?.filter { replaceId == null || it.id != replaceId }
                            ?.mapNotNull { resolveEffectiveVariantId(it.catalogExerciseId, it.catalogVariantId) }
                            ?.toSet()
                            .orEmpty()
                    }
                    val catalog = viewModel { ExerciseCatalogViewModel(container.catalog) }
                    val select: (CatalogExercise) -> Unit = { backStack.pickExercise(editor, dayId, replaceId, it) }
                    val mode = if (replaceId != null) {
                        ExerciseCatalogMode.DayReplace(
                            currentExerciseName = replaceSlot?.name.orEmpty(),
                            excludeCatalogExerciseId = replaceSlot?.catalogExerciseId,
                            excludeCatalogVariantId = replaceSlot?.catalogVariantId
                                ?: replaceSlot?.catalogExerciseId?.let { "$it:base" },
                            inDayExerciseIds = inDayExerciseIds,
                            inDayVariantIds = inDayVariantIds,
                        )
                    } else {
                        ExerciseCatalogMode.DayPick(
                            inDayExerciseIds = inDayExerciseIds,
                            inDayVariantIds = inDayVariantIds,
                        )
                    }
                    ExerciseCatalogScreen(
                        viewModel = catalog,
                        onBack = back,
                        onOpenExercise = { backStack.add(PickExerciseCardRoute(dayId, replaceId, it)) },
                        mode = mode,
                        onSelect = select,
                        onCreate = { backStack.add(CreateExerciseRoute(dayId, it, replaceId)) },
                        onOpenExerciseVariants = { id, variantIds ->
                            backStack.add(PickExerciseCardRoute(dayId, replaceId, id, variantIds))
                        },
                    )
                }
                entry<PickExerciseCardRoute> { route ->
                    val (dayId, replaceId, exerciseId, allowedVariantIds) = route
                    val editor = programEditor(
                        backStack = backStack,
                        storeHolder = programEditorStore,
                        wasOpened = programEditorOpened,
                        onMarkOpened = { programEditorOpened = true },
                        container = container,
                    )
                    val editorState by editor.uiState.collectAsStateWithLifecycle()
                    val day = remember(editorState.days, dayId) {
                        editorState.days.find { it.id == dayId }
                    }
                    val replaceSlot = remember(day, replaceId) {
                        replaceId?.let { id -> day?.exercises?.find { it.id == id } }
                    }
                    val alreadyInDay = remember(day, replaceId, exerciseId) {
                        day?.exercises
                            ?.any { (replaceId == null || it.id != replaceId) && it.catalogExerciseId == exerciseId } == true
                    }
                    val inDayVariantIds = remember(day, replaceId) {
                        day?.exercises
                            ?.filter { replaceId == null || it.id != replaceId }
                            ?.mapNotNull { resolveEffectiveVariantId(it.catalogExerciseId, it.catalogVariantId) }
                            ?.toSet()
                            .orEmpty()
                    }
                    val oneRmFormula = remember(container.workoutPreferences) {
                        container.workoutPreferences.preferences
                            .map { it.oneRmFormula }
                            .distinctUntilChanged()
                    }
                    val card = viewModel {
                        ExerciseCardViewModel(
                            exerciseId, container.catalog, container.workouts, oneRmFormula, container.bodyMeasurements,
                        )
                    }
                    val mode = if (replaceId != null) {
                        val preview = replaceSlot?.let { slot ->
                            DayReplacePreview(
                                sourceType = slot.type,
                                sourceSummary = formatRecommendation(slot.heavyValidation.sets.value, slot.goal),
                                sourceHeavySets = slot.heavyValidation.sets.value,
                                alternatingWeeks = editorState.alternatingWeeks,
                                lightWeekRule = editorState.lightWeekRule,
                            )
                        }
                        ExerciseCardMode.DayReplace(
                            alreadyInDay = alreadyInDay,
                            inDayVariantIds = inDayVariantIds,
                            preview = preview,
                            excludeVariantId = replaceSlot?.catalogVariantId
                                ?: replaceSlot?.catalogExerciseId?.let { "$it:base" },
                        )
                    } else {
                        ExerciseCardMode.DayPick(
                            alreadyInDay = alreadyInDay,
                            inDayVariantIds = inDayVariantIds,
                        )
                    }
                    ExerciseCardScreen(
                        viewModel = card,
                        mode = mode,
                        onBack = back,
                        onSelect = { backStack.pickExercise(editor, dayId, replaceId, it) },
                        allowedVariantIds = allowedVariantIds.toSet(),
                    )
                }
                entry<CreateExerciseRoute> { route ->
                    val editor = programEditor(
                        backStack = backStack,
                        storeHolder = programEditorStore,
                        wasOpened = programEditorOpened,
                        onMarkOpened = { programEditorOpened = true },
                        container = container,
                    )
                    val exercise = viewModel { ExerciseEditorViewModel(container.catalog) }
                    var editorOpened by rememberSaveable { mutableStateOf(false) }
                    LaunchedEffect(route) {
                        if (exercise.uiState.value.draft == null && editor.uiState.value.editing) {
                            if (editorOpened) backStack.popBack()
                            else {
                                exercise.open(route.name)
                                editorOpened = true
                            }
                        }
                    }
                    val submitMode = if (route.replaceId != null) {
                        ExerciseEditorSubmitMode.CreateForDayReplace
                    } else {
                        ExerciseEditorSubmitMode.CreateForDayPick
                    }
                    ExerciseEditorDestination(exercise, submitMode, back) {
                        backStack.pickExercise(editor, route.dayId, route.replaceId, it)
                    }
                }
                entry<WorkoutRoute> { route ->
                    val id = route.workoutId
                    WorkoutScreen(
                        id = id,
                        activeWorkout = container.activeWorkout,
                        onBack = back,
                        onOpenReplacement = { exerciseId -> backStack.add(WorkoutReplaceRoute(id, exerciseId)) },
                        onFinished = {
                            if (backStack.lastOrNull() == route) {
                                backStack.popUpTo(inclusive = true) { it == route }
                                backStack.add(WorkoutSummaryRoute(id))
                            }
                        },
                        catalog = container.catalog,
                    )
                }
                entry<WorkoutSummaryRoute> { route ->
                    val id = route.workoutId
                    val summary = viewModel {
                        WorkoutSummaryViewModel(
                            workoutId = id,
                            workouts = container.workouts,
                            preferencesStore = container.workoutPreferences,
                            achievementMarkers = container.achievementMarkers,
                            bodyMeasurements = container.bodyMeasurements,
                        )
                    }
                    WorkoutSummaryScreen(
                        viewModel = summary,
                        onDone = { backStack.popUpTo { it == HomeRoute } },
                    )
                }
                entry<WorkoutReplaceRoute> { route ->
                    val (workoutId, exerciseId) = route
                    LaunchedEffect(container.activeWorkout, workoutId) { container.activeWorkout.open(workoutId) }
                    val workoutState by container.activeWorkout.uiState.collectAsStateWithLifecycle()
                    val session = workoutState.session?.takeIf { it.summary.id == workoutId }
                    val slot = remember(session, exerciseId) {
                        session?.exercises?.find { it.id == exerciseId }
                    }
                    val unavailable = workoutState.sessionLoaded && (
                        session == null ||
                            session.summary.finishedAtMillis != null ||
                            slot == null ||
                            slot.sets.isNotEmpty()
                        )
                    var exited by remember { mutableStateOf(false) }
                    LaunchedEffect(unavailable) {
                        if (unavailable && !exited) {
                            exited = true
                            backStack.popUpTo { it == WorkoutRoute(workoutId) }
                        }
                    }
                    if (session == null || slot == null) {
                        CircularProgressIndicator()
                        return@entry
                    }
                    val inWorkoutExerciseIds = remember(session, exerciseId) {
                        session.exercises
                            .filter { it.id != exerciseId }
                            .mapNotNull { it.catalogExerciseId }
                            .toSet()
                    }
                    val inWorkoutVariantIds = remember(session, exerciseId) {
                        session.exercises
                            .filter { it.id != exerciseId }
                            .mapNotNull { resolveEffectiveVariantId(it.catalogExerciseId, it.catalogVariantId) }
                            .toSet()
                    }
                    val catalog = viewModel { ExerciseCatalogViewModel(container.catalog) }
                    val mode = ExerciseCatalogMode.WorkoutReplace(
                        currentExerciseName = slot.name,
                        currentExerciseType = slot.type,
                        excludeCatalogExerciseId = slot.catalogExerciseId,
                        excludeCatalogVariantId = slot.catalogVariantId
                            ?: slot.catalogExerciseId?.let { "$it:base" },
                        inWorkoutExerciseIds = inWorkoutExerciseIds,
                        inWorkoutVariantIds = inWorkoutVariantIds,
                        originalExerciseName = slot.originalExercise?.name,
                    )
                    ExerciseCatalogScreen(
                        viewModel = catalog,
                        onBack = back,
                        onOpenExercise = { catalogExerciseId ->
                            backStack.add(WorkoutReplaceCardRoute(workoutId, exerciseId, catalogExerciseId))
                        },
                        mode = mode,
                        onSelect = { chosen ->
                            container.activeWorkout.replaceExercise(exerciseId, chosen)
                            backStack.popUpTo { it == WorkoutRoute(workoutId) }
                        },
                        onRevertOriginal = slot.originalExercise?.let {
                            {
                                container.activeWorkout.revertExercise(exerciseId)
                                backStack.popUpTo { it == WorkoutRoute(workoutId) }
                            }
                        },
                        onOpenExerciseVariants = { catalogExerciseId, variantIds ->
                            backStack.add(WorkoutReplaceCardRoute(workoutId, exerciseId, catalogExerciseId, variantIds))
                        },
                    )
                }
                entry<WorkoutReplaceCardRoute> { route ->
                    val (workoutId, exerciseId, catalogExerciseId, allowedVariantIds) = route
                    val workoutState by container.activeWorkout.uiState.collectAsStateWithLifecycle()
                    val session = workoutState.session?.takeIf { it.summary.id == workoutId }
                    val alreadyInWorkout = remember(session, exerciseId, catalogExerciseId) {
                        session?.exercises?.any {
                            it.id != exerciseId && it.catalogExerciseId == catalogExerciseId
                        } == true
                    }
                    val inWorkoutVariantIds = remember(session, exerciseId) {
                        session?.exercises
                            ?.filter { it.id != exerciseId }
                            ?.mapNotNull { resolveEffectiveVariantId(it.catalogExerciseId, it.catalogVariantId) }
                            ?.toSet()
                            .orEmpty()
                    }
                    val slot = remember(session, exerciseId) {
                        session?.exercises?.find { it.id == exerciseId }
                    }
                    val oneRmFormula = remember(container.workoutPreferences) {
                        container.workoutPreferences.preferences
                            .map { it.oneRmFormula }
                            .distinctUntilChanged()
                    }
                    val card = viewModel {
                        ExerciseCardViewModel(
                            catalogExerciseId, container.catalog, container.workouts, oneRmFormula, container.bodyMeasurements,
                        )
                    }
                    ExerciseCardScreen(
                        viewModel = card,
                        mode = ExerciseCardMode.WorkoutReplace(
                            alreadyInWorkout = alreadyInWorkout,
                            inWorkoutVariantIds = inWorkoutVariantIds,
                            excludeVariantId = slot?.catalogVariantId
                                ?: slot?.catalogExerciseId?.let { "$it:base" },
                        ),
                        onBack = back,
                        onSelect = { chosen ->
                            container.activeWorkout.replaceExercise(exerciseId, chosen)
                            backStack.popUpTo { it == WorkoutRoute(workoutId) }
                        },
                        allowedVariantIds = allowedVariantIds.toSet(),
                    )
                }
                entry<WorkoutDetailsRoute> { route ->
                    val id = route.workoutId
                    val details = viewModel {
                        WorkoutDetailsViewModel(
                            id,
                            container.workouts,
                            container.catalog,
                            preferencesStore = container.workoutPreferences,
                            bodyMeasurements = container.bodyMeasurements,
                        )
                    }
                    WorkoutDetailsScreen(id, details, back)
                }
                entry<AchievementsRoute> {
                    val oneRmFormula = remember(container.workoutPreferences) {
                        container.workoutPreferences.preferences
                            .map { it.oneRmFormula }
                            .distinctUntilChanged()
                    }
                    val achievements = viewModel {
                        AchievementsViewModel(
                            workouts = container.workouts,
                            oneRmFormula = oneRmFormula,
                            weekSelection = container.analyticsWeekSelection,
                            bodyMeasurements = container.bodyMeasurements,
                        )
                    }
                    AchievementsScreen(
                        viewModel = achievements,
                        onBack = back,
                        onOpenWorkout = { workoutId ->
                            backStack.navigateSingleTop(WorkoutDetailsRoute(workoutId))
                        },
                        onOpenExercise = { exerciseId ->
                            backStack.navigateSingleTop(ExerciseCardRoute(exerciseId))
                        },
                    )
                }
                entry<MuscleMapRoute> { route ->
                    val analytics = viewModel {
                        AnalyticsViewModel(
                            workouts = container.workouts,
                            preferencesStore = container.workoutPreferences,
                            weekSelection = container.analyticsWeekSelection,
                        )
                    }
                    MuscleMapScreen(
                        viewModel = analytics,
                        onBack = back,
                        onOpenExerciseDetails = { exerciseId ->
                            backStack.navigateSingleTop(ExerciseCardRoute(exerciseId))
                        },
                        initialSelectedZone = route.preselectedZone,
                        muscleMapViewport = muscleMapInteractiveViewport,
                    )
                }
                entry<WeeklyBalanceRoute> {
                    val analytics = viewModel {
                        AnalyticsViewModel(
                            workouts = container.workouts,
                            preferencesStore = container.workoutPreferences,
                            weekSelection = container.analyticsWeekSelection,
                        )
                    }
                    WeeklyBalanceScreen(
                        viewModel = analytics,
                        onBack = back,
                    )
                }
                entry<WeeklyFactsRoute> {
                    val analytics = viewModel {
                        AnalyticsViewModel(
                            workouts = container.workouts,
                            preferencesStore = container.workoutPreferences,
                            weekSelection = container.analyticsWeekSelection,
                        )
                    }
                    WeeklyFactsScreen(
                        viewModel = analytics,
                        onBack = back,
                        onOpenMuscleMap = { zone ->
                            backStack.add(MuscleMapRoute(preselectedZone = zone))
                        },
                        onOpenWorkoutDetails = { workoutId ->
                            backStack.add(WorkoutDetailsRoute(workoutId))
                        },
                        onOpenDynamicsFact = { action ->
                            container.analyticsDynamicsHandoff.request(action)
                            back()
                        },
                    )
                }
                entry<BodyMeasurementsRoute> {
                    val bodyMeasurements = viewModel {
                        BodyMeasurementsViewModel(container.bodyMeasurements)
                    }
                    BodyMeasurementsScreen(
                        viewModel = bodyMeasurements,
                        onBack = back,
                        onOpenHistory = {
                            backStack.navigateSingleTop(MeasurementHistoryRoute())
                        },
                        onOpenArchive = { backStack.navigateSingleTop(ArchivedBodyMetricsRoute) },
                        onOpenChart = { metricId ->
                            backStack.navigateSingleTop(BodyMetricChartRoute(metricId))
                        },
                    )
                }
                entry<BodyMetricChartRoute> { route ->
                    val chartViewModel = viewModel {
                        BodyMetricChartViewModel(
                            metricId = route.metricId,
                            repository = container.bodyMeasurements,
                            preferencesStore = container.workoutPreferences,
                        )
                    }
                    BodyMetricChartScreen(
                        viewModel = chartViewModel,
                        onBack = back,
                        onOpenEntry = { entryId ->
                            backStack.navigateSingleTop(MeasurementEntryEditorRoute(entryId))
                        },
                    )
                }
                entry<MeasurementHistoryRoute> { route ->
                    val historyViewModel = viewModel {
                        MeasurementHistoryViewModel(
                            repository = container.bodyMeasurements,
                            initialMetricId = route.metricId,
                        )
                    }
                    MeasurementHistoryScreen(
                        viewModel = historyViewModel,
                        onBack = back,
                        onOpenEntry = { entryId ->
                            backStack.navigateSingleTop(MeasurementEntryEditorRoute(entryId))
                        },
                    )
                }
                entry<MeasurementEntryEditorRoute> { route ->
                    val editorViewModel = viewModel {
                        MeasurementEntryEditorViewModel(
                            entryId = route.entryId,
                            repository = container.bodyMeasurements,
                        )
                    }
                    MeasurementEntryEditorScreen(
                        viewModel = editorViewModel,
                        onBack = back,
                    )
                }
                entry<ArchivedBodyMetricsRoute> {
                    val archivedMetrics = viewModel {
                        ArchivedBodyMetricsViewModel(container.bodyMeasurements)
                    }
                    ArchivedBodyMetricsScreen(
                        viewModel = archivedMetrics,
                        onBack = back,
                        onOpenHistory = { metricId ->
                            backStack.navigateSingleTop(MeasurementHistoryRoute(metricId))
                        },
                        onOpenChart = { metricId ->
                            backStack.navigateSingleTop(BodyMetricChartRoute(metricId))
                        },
                    )
                }
                entry<DataManagementRoute> {
                    DataManagementScreen(
                        exporter = container.exporter,
                        onBack = back,
                        onEraseLocalData = onEraseLocalData,
                    )
                }
                entry<AboutAppRoute> {
                    AboutAppScreen(
                        updates = container.updates,
                        onBack = back,
                        onOpenReleaseHistory = {
                            backStack.navigateSingleTop(ReleaseHistoryRoute())
                        },
                        onOpenUpdateNotes = {
                            backStack.navigateSingleTop(ReleaseHistoryRoute(refreshOnOpen = true))
                        },
                        onOpenLegalDocument = {
                            backStack.navigateSingleTop(LegalDocumentRoute(it.name))
                        },
                        onOpenLicenses = {
                            backStack.navigateSingleTop(AppLicensesRoute)
                        },
                    )
                }
                entry<ReleaseHistoryRoute> { route ->
                    val history = viewModel {
                        ReleaseHistoryViewModel(container.releaseHistory, currentUpdateChannel, route.refreshOnOpen)
                    }
                    val state by history.uiState.collectAsStateWithLifecycle()
                    ReleaseHistoryScreen(state, onBack = back, onRefresh = history::refresh)
                }
                entry<LegalDocumentRoute> { route ->
                    val document = LegalDocument.valueOf(route.document)
                    OfflineLegalDocumentScreen(document, onBack = back, onOpenDocument = {
                        backStack.add(LegalDocumentRoute(it.name, visitId = backStack.size))
                    })
                }
                entry<AppLicensesRoute> {
                    AppLicensesScreen(onBack = back, onOpenNotice = {
                        backStack.navigateSingleTop(LicenseNoticeRoute(it.name))
                    })
                }
                entry<LicenseNoticeRoute> { route ->
                    val notice = LicenseNotice.valueOf(route.notice)
                    LicenseNoticeScreen(notice, onBack = back)
                }
                entry<BrowseCatalogRoute> {
                    val catalog = viewModel { ExerciseCatalogViewModel(container.catalog) }
                    ExerciseCatalogScreen(
                        viewModel = catalog,
                        onBack = back,
                        onOpenExercise = { backStack.add(ExerciseCardRoute(it)) },
                        onCreate = { backStack.add(CreateCatalogExerciseRoute(it)) },
                        onOpenExerciseVariants = { id, variantIds ->
                            backStack.add(ExerciseCardRoute(id, variantIds))
                        },
                    )
                }
                entry<CreateCatalogExerciseRoute> { route ->
                    val exercise = viewModel { ExerciseEditorViewModel(container.catalog) }
                    var editorOpened by rememberSaveable { mutableStateOf(false) }
                    LaunchedEffect(route) {
                        if (exercise.uiState.value.draft == null) {
                            if (editorOpened) backStack.popBack()
                            else {
                                exercise.open(route.name)
                                editorOpened = true
                            }
                        }
                    }
                    ExerciseEditorDestination(
                        editor = exercise,
                        submitMode = ExerciseEditorSubmitMode.CreateFromCatalog,
                        onBack = back,
                    ) { saved ->
                        backStack.popUpTo(inclusive = true) { it is CreateCatalogExerciseRoute }
                        backStack.add(ExerciseCardRoute(saved.id))
                    }
                }
                entry<ExerciseCardRoute> { route ->
                    val oneRmFormula = remember(container.workoutPreferences) {
                        container.workoutPreferences.preferences
                            .map { it.oneRmFormula }
                            .distinctUntilChanged()
                    }
                    val card = viewModel {
                        ExerciseCardViewModel(
                            route.exerciseId, container.catalog, container.workouts, oneRmFormula, container.bodyMeasurements,
                        )
                    }
                    ExerciseCardScreen(
                        viewModel = card,
                        mode = ExerciseCardMode.SettingsBrowse,
                        onBack = back,
                        onEdit = { backStack.add(EditExerciseRoute(it.id)) },
                        allowedVariantIds = route.allowedVariantIds.toSet(),
                    )
                }
                entry<EditExerciseRoute> { route ->
                    val id = route.exerciseId
                    val exercise = viewModel { ExerciseEditorViewModel(container.catalog) }
                    var editorOpened by rememberSaveable { mutableStateOf(false) }
                    LaunchedEffect(route) {
                        if (exercise.uiState.value.draft != null) return@LaunchedEffect
                        val stored = if (editorOpened) null
                        else container.catalog.allExercises.first().find { it.id == id && it.isCustom }
                        if (stored == null) backStack.popBack()
                        else {
                            exercise.open(stored)
                            editorOpened = true
                        }
                    }
                    ExerciseEditorDestination(exercise, ExerciseEditorSubmitMode.Edit, back) { backStack.popBack() }
                }
                entry<DeveloperMenuRoute> {
                    DeveloperMenuScreen(
                        demoModeEnabled = demoModeEnabled,
                        onToggleDemoMode = onToggleDemoMode,
                        onResetDemoData = onResetDemoData,
                        onBack = back,
                    )
                }
            },
        )

        BackHandler(enabled = onRoot && selectedTab != RootTab.Home) {
            selectedTab = RootTab.Home
        }
        if (onRoot) {
            val context = LocalContext.current
            val scrollScope = key(selectedTab) { rememberCoroutineScope() }
            var settingsTabTapCount by remember { mutableIntStateOf(0) }
            var developerToast by remember { mutableStateOf<Toast?>(null) }
            LaunchedEffect(selectedTab) {
                settingsTabTapCount = 0
                developerToast?.cancel()
                developerToast = null
            }
            DisposableEffect(Unit) {
                onDispose {
                    developerToast?.cancel()
                    developerToast = null
                }
            }
            FittyBottomBar(
                items = bottomTabs.map { it.item },
                selectedIndex = selectedTab.ordinal,
                scrollState = bottomTabs[selectedTab.ordinal].scrollState,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { index ->
                val tab = RootTab.entries[index]
                val tappedTab = bottomTabs[index]
                if (tab != selectedTab) {
                    selectedTab = tab
                } else {
                    if (tappedTab.scrollState.canScrollBackward) {
                        scrollScope.launch { tappedTab.scrollToTop() }
                    }
                    if (tab == RootTab.Settings) {
                        val next = settingsTabTapCount + 1
                        if (next >= DEVELOPER_MENU_TAPS) {
                            settingsTabTapCount = 0
                            developerToast?.cancel()
                            developerToast = null
                            backStack.navigateSingleTop(DeveloperMenuRoute)
                        } else {
                            settingsTabTapCount = next
                            val remaining = DEVELOPER_MENU_TAPS - next
                            if (remaining <= DEVELOPER_MENU_HINT_THRESHOLD) {
                                developerToast?.cancel()
                                developerToast = Toast.makeText(
                                    context,
                                    developerCountdownMessage(remaining),
                                    Toast.LENGTH_SHORT,
                                ).also { it.show() }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val DEVELOPER_MENU_TAPS = 10
private const val DEVELOPER_MENU_HINT_THRESHOLD = 3

private fun developerCountdownMessage(remaining: Int): String {
    val word = when {
        remaining % 10 == 1 && remaining % 100 != 11 -> "нажатие"
        remaining % 10 in 2..4 && remaining % 100 !in 12..14 -> "нажатия"
        else -> "нажатий"
    }
    return "Осталось $remaining $word до меню разработчика"
}

private fun NavBackStack<NavKey>.popBack() {
    if (size > 1) removeAt(lastIndex)
}

private fun NavBackStack<NavKey>.navigateSingleTop(route: NavKey) {
    if (lastOrNull() != route) add(route)
}

private fun NavBackStack<NavKey>.popUpTo(
    inclusive: Boolean = false,
    predicate: (NavKey) -> Boolean,
): Boolean {
    val index = indexOfLast(predicate)
    if (index < 0) return false
    val targetSize = if (inclusive) index else index + 1
    while (size > targetSize && size > 1) {
        removeAt(lastIndex)
    }
    return true
}

private fun NavBackStack<NavKey>.pickExercise(
    editor: ProgramEditorViewModel,
    dayId: Long,
    replaceId: Long?,
    exercise: CatalogExercise,
) {
    editor.selectExercise(exercise, replaceId)
    popUpTo { it == DayEditorRoute(dayId) }
}

@Composable
private fun programEditor(
    backStack: NavBackStack<NavKey>,
    storeHolder: ProgramEditorStoreHolder,
    wasOpened: Boolean,
    onMarkOpened: () -> Unit,
    container: AppContainer,
): ProgramEditorViewModel {
    val programRoute = remember(backStack.size) {
        backStack.lastOrNull { it is ProgramEditorRoute } as? ProgramEditorRoute
    }
    val editor = viewModel<ProgramEditorViewModel>(viewModelStoreOwner = storeHolder) {
        ProgramEditorViewModel(container.programs, ::elapsedRealtime, container.workouts)
    }
    val currentMarkOpened by rememberUpdatedState(onMarkOpened)
    LaunchedEffect(programRoute) {
        if (editor.isEditing) return@LaunchedEffect
        val route = programRoute ?: return@LaunchedEffect
        val id = route.programId
        val program = if (id == null || wasOpened) null else container.programs.observeProgram(id).first()
        if (wasOpened || (id != null && program == null)) {
            backStack.popUpTo(inclusive = true) { it is ProgramEditorRoute }
        } else {
            editor.openEditor(program)
            currentMarkOpened()
        }
    }
    return editor
}

@Composable
private fun ProgramEditorDestination(editor: ProgramEditorViewModel, backStack: NavBackStack<NavKey>) {
    val state by editor.uiState.collectAsStateWithLifecycle()
    if (!state.editing) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val exit: () -> Unit = { backStack.popUpTo(inclusive = true) { it is ProgramEditorRoute } }
    val back = {
        val current = editor.uiState.value
        if (!current.saving) {
            if (current.hasChanges) confirmDiscard = true else exit()
        }
    }
    BackHandler(onBack = back)
    if (confirmDiscard) {
        FittyConfirmationSheet(
            title = "Выйти без сохранения?",
            confirmLabel = "Выйти без сохранения",
            dismissLabel = "Остаться в редакторе",
            onConfirm = {
                editor.dismissDayUndo()
                exit()
            },
            onDismiss = { confirmDiscard = false },
            destructive = true,
        )
    }
    ProgramEditorScreen(
        viewModel = editor,
        onBack = back,
        onEditDay = { backStack.add(DayEditorRoute(it)) },
        onSaved = exit,
    )
}

@Composable
private fun ExerciseEditorDestination(
    editor: ExerciseEditorViewModel,
    submitMode: ExerciseEditorSubmitMode,
    onBack: () -> Unit,
    onSaved: (CatalogExercise) -> Unit,
) {
    val state by editor.uiState.collectAsStateWithLifecycle()
    UiEventEffect(state.pendingEvent, editor::consumeEvent) { event ->
        if (event is ExerciseEditorEvent.Saved) onSaved(event.exercise)
    }
    ExerciseEditorScreen(editor, onBack, submitMode = submitMode)
}
