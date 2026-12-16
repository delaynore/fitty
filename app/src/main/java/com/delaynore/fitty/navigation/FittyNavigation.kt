package com.delaynore.fitty.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.delaynore.fitty.domain.resolveEffectiveVariantId
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navigation
import androidx.navigation.toRoute
import com.delaynore.fitty.AppContainer
import com.delaynore.fitty.data.documents.LegalDocument
import com.delaynore.fitty.data.documents.LicenseNotice
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.updates.currentUpdateChannel
import com.delaynore.fitty.domain.DayReplacePreview
import com.delaynore.fitty.domain.HistoryViewMode
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.ui.BottomBarContentPadding
import com.delaynore.fitty.ui.BottomTabIcon
import com.delaynore.fitty.ui.BottomTabItem
import com.delaynore.fitty.ui.FittyBottomBar
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.documents.OfflineLegalDocumentScreen
import com.delaynore.fitty.ui.exercises.ExerciseCardMode
import com.delaynore.fitty.ui.exercises.ExerciseCardScreen
import com.delaynore.fitty.ui.exercises.ExerciseCardViewModel
import com.delaynore.fitty.ui.exercises.ExerciseCatalogMode
import com.delaynore.fitty.ui.exercises.ExerciseCatalogScreen
import com.delaynore.fitty.ui.exercises.ExerciseCatalogViewModel
import com.delaynore.fitty.ui.exercises.ExerciseEditorScreen
import com.delaynore.fitty.ui.exercises.ExerciseEditorSubmitMode
import com.delaynore.fitty.ui.exercises.ExerciseEditorViewModel
import com.delaynore.fitty.ui.history.HistoryScreen
import com.delaynore.fitty.ui.history.HistoryViewModel
import com.delaynore.fitty.ui.history.WorkoutDetailsScreen
import com.delaynore.fitty.ui.history.WorkoutDetailsViewModel
import com.delaynore.fitty.ui.home.HomeScreen
import com.delaynore.fitty.ui.home.HomeViewModel
import com.delaynore.fitty.ui.programs.ProgramEditorScreen
import com.delaynore.fitty.ui.programs.ProgramEditorViewModel
import com.delaynore.fitty.platform.elapsedRealtime
import com.delaynore.fitty.ui.programs.ProgramsScreen
import com.delaynore.fitty.ui.programs.ProgramsViewModel
import com.delaynore.fitty.ui.programs.TrainingDayEditorScreen
import com.delaynore.fitty.ui.settings.AppLicensesScreen
import com.delaynore.fitty.ui.settings.LicenseNoticeScreen
import com.delaynore.fitty.ui.settings.PostUpdateNotesEffect
import com.delaynore.fitty.ui.settings.PostUpdateNotesViewModel
import com.delaynore.fitty.ui.settings.SettingsScreen
import com.delaynore.fitty.ui.settings.ReleaseHistoryScreen
import com.delaynore.fitty.ui.settings.ReleaseHistoryViewModel
import com.delaynore.fitty.ui.settings.SettingsViewModel
import com.delaynore.fitty.ui.settings.UpdateInstallerEffect
import com.delaynore.fitty.ui.workout.WorkoutScreen
import com.delaynore.fitty.ui.workout.WorkoutSummaryScreen
import com.delaynore.fitty.ui.workout.WorkoutSummaryViewModel
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.exercises.ExerciseEditorEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

internal enum class RootTab { Home, History, Settings }

// Serialization looks up object instances reflectively on the JVM.
@Serializable internal object HomeRoute
@Serializable internal object ProgramsRoute
@Serializable private data class ProgramEditorGraph(val programId: Long? = null)
@Serializable internal object ProgramEditorRoute
@Serializable private data class DayEditorRoute(val dayId: Long)
private const val DAY_EDITOR_SLIDE_DURATION_MILLIS = 360
// Exercise picking routes repeat flat dayId and replaceId fields: a nested @Serializable argument
// would need a custom NavType. pickExercise keeps the shared selection logic in one place.
@Serializable private data class PickExerciseRoute(val dayId: Long, val replaceId: Long? = null)
@Serializable private data class PickExerciseCardRoute(
    val dayId: Long,
    val replaceId: Long?,
    val exerciseId: String,
    val allowedVariantIds: List<String> = emptyList(),
)
@Serializable private data class CreateExerciseRoute(val dayId: Long, val name: String, val replaceId: Long?)
@Serializable private data class WorkoutRoute(val workoutId: Long)
@Serializable private data class WorkoutSummaryRoute(val workoutId: Long)
@Serializable private data class WorkoutReplaceRoute(val workoutId: Long, val exerciseId: Long)
@Serializable private data class WorkoutReplaceCardRoute(
    val workoutId: Long,
    val exerciseId: Long,
    val catalogExerciseId: String,
    val allowedVariantIds: List<String> = emptyList(),
)
@Serializable private data class WorkoutDetailsRoute(val workoutId: Long)
@Serializable internal object BrowseCatalogRoute
@Serializable private data class ReleaseHistoryRoute(val refreshOnOpen: Boolean = false)
@Serializable private data class LegalDocumentRoute(val document: String)
@Serializable internal object AppLicensesRoute
@Serializable private data class LicenseNoticeRoute(val notice: String)
@Serializable private data class CreateCatalogExerciseRoute(val name: String = "")
@Serializable private data class ExerciseCardRoute(
    val exerciseId: String,
    val allowedVariantIds: List<String> = emptyList(),
)
@Serializable private data class EditExerciseRoute(val exerciseId: String)

private data class BottomTab(
    val item: BottomTabItem,
    val scrollState: ScrollableState,
    val scrollToTop: suspend () -> Unit,
)

internal data class WorkoutDeepLink(
    val workoutId: Long,
    val exerciseId: Long? = null,
)

@Composable
internal fun FittyNavigation(
    container: AppContainer,
    deepLink: WorkoutDeepLink? = null,
    onConsumeDeepLink: (WorkoutDeepLink) -> Unit = {},
    demoModeEnabled: Boolean = false,
    onToggleDemoMode: (Boolean) -> Unit = {},
    onResetDemoData: () -> Unit = {},
    onEraseLocalData: () -> Unit = {},
) {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val destination = current?.destination
    val onRoot = destination?.hasRoute<HomeRoute>() == true
    var selectedTab by rememberSaveable { mutableStateOf(RootTab.Home) }
    val back: () -> Unit = { nav.popBackStack() }
    val homeScroll = rememberScrollState()
    val historyListState = rememberLazyListState()
    val historyCalendarListState = rememberLazyListState()
    val settingsScroll = rememberScrollState()
    val workoutPreferences by container.workoutPreferences.preferences.collectAsStateWithLifecycle()
    val activeHistoryScrollState = if (workoutPreferences.historyViewMode == HistoryViewMode.CALENDAR) {
        historyCalendarListState
    } else {
        historyListState
    }
    val bottomTabs = remember(homeScroll, activeHistoryScrollState, settingsScroll) {
        listOf(
            BottomTab(BottomTabItem("Главная", BottomTabIcon.Home), homeScroll) {
                homeScroll.animateScrollTo(0)
            },
            BottomTab(BottomTabItem("История", BottomTabIcon.History), activeHistoryScrollState) {
                activeHistoryScrollState.animateScrollToItem(0)
            },
            BottomTab(BottomTabItem("Настройки", BottomTabIcon.Settings), settingsScroll) {
                settingsScroll.animateScrollTo(0)
            },
        )
    }
    val settingsVisible = onRoot && selectedTab == RootTab.Settings
    UpdateInstallerEffect(container.updates, container.updateInstaller) { settingsVisible }
    val postUpdateNotes = viewModel {
        PostUpdateNotesViewModel(container.postUpdateNotes, container.releaseHistory, currentUpdateChannel)
    }
    PostUpdateNotesEffect(
        viewModel = postUpdateNotes,
        workouts = container.workouts,
        homeVisible = onRoot && selectedTab == RootTab.Home && deepLink == null,
        onOpenHistory = { nav.navigate(ReleaseHistoryRoute()) { launchSingleTop = true } },
    )

    val currentOnConsumeDeepLink by rememberUpdatedState(onConsumeDeepLink)
    val graphReady = destination != null
    LaunchedEffect(deepLink, graphReady) {
        val link = deepLink ?: return@LaunchedEffect
        if (!graphReady) return@LaunchedEffect
        container.activeWorkout.open(link.workoutId)
        link.exerciseId?.let { container.activeWorkout.focusExerciseById(link.workoutId, it) }
        val alreadyOnWorkout = nav.currentBackStackEntry?.destination?.hasRoute<WorkoutRoute>() == true
        if (!alreadyOnWorkout) {
            selectedTab = RootTab.Home
            nav.navigate(WorkoutRoute(link.workoutId)) {
                popUpTo<HomeRoute> { inclusive = false }
                launchSingleTop = true
            }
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
                if (selectedTab == swipeTab && nav.currentDestination?.hasRoute<HomeRoute>() == true) {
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
        NavHost(
            navController = nav,
            startDestination = HomeRoute,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
        ) {
            composable<HomeRoute> {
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
                                    selectedTab == RootTab.Home &&
                                        current?.destination?.hasRoute<HomeRoute>() == true &&
                                        nav.currentDestination?.hasRoute<HomeRoute>() == true
                                }
                                HomeScreen(
                                    viewModel = home,
                                    onCreateProgram = {
                                        if (selectedTab == tab) nav.navigate(ProgramEditorGraph())
                                    },
                                    onPrograms = { if (selectedTab == tab) nav.navigate(ProgramsRoute) },
                                    onWorkout = { if (homeActive()) nav.navigate(WorkoutRoute(it)) },
                                    scrollState = homeScroll,
                                    bottomContentPadding = BottomBarContentPadding,
                                    canOpenWorkout = homeActive,
                                )
                            }
                            RootTab.History -> {
                                val history = viewModel {
                                    HistoryViewModel(container.workouts, container.workoutPreferences)
                                }
                                HistoryScreen(
                                    viewModel = history,
                                    listState = historyListState,
                                    calendarListState = historyCalendarListState,
                                    bottomContentPadding = BottomBarContentPadding,
                                ) {
                                    if (selectedTab == tab) nav.navigate(WorkoutDetailsRoute(it))
                                }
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
                                    exporter = container.exporter,
                                    onBrowseExercises = {
                                        if (selectedTab == tab) nav.navigate(BrowseCatalogRoute)
                                    },
                                    onOpenReleaseHistory = {
                                        if (selectedTab == tab) nav.navigate(ReleaseHistoryRoute()) { launchSingleTop = true }
                                    },
                                    onOpenUpdateNotes = {
                                        if (selectedTab == tab) {
                                            nav.navigate(ReleaseHistoryRoute(refreshOnOpen = true)) { launchSingleTop = true }
                                        }
                                    },
                                    onOpenLegalDocument = {
                                        if (selectedTab == tab) nav.navigate(LegalDocumentRoute(it.name)) { launchSingleTop = true }
                                    },
                                    onOpenLicenses = {
                                        if (selectedTab == tab) nav.navigate(AppLicensesRoute) { launchSingleTop = true }
                                    },
                                    scrollState = settingsScroll,
                                    bottomContentPadding = BottomBarContentPadding,
                                    demoModeEnabled = demoModeEnabled,
                                    onToggleDemoMode = onToggleDemoMode,
                                    onResetDemoData = onResetDemoData,
                                    onEraseLocalData = onEraseLocalData,
                                )
                            }
                        }
                    }
                }
            }
            composable<ProgramsRoute> {
                val programs = viewModel {
                    ProgramsViewModel(container.programs, container.workouts, container.catalog)
                }
                ProgramsScreen(
                    viewModel = programs,
                    onBack = back,
                    onCreate = { nav.navigate(ProgramEditorGraph()) },
                    onOpenProgram = { nav.navigate(ProgramEditorGraph(it)) },
                    onSelected = { nav.popBackStack<HomeRoute>(inclusive = false) },
                )
            }
            navigation<ProgramEditorGraph>(startDestination = ProgramEditorRoute) {
                composable<ProgramEditorRoute>(
                    exitTransition = {
                        if (targetState.destination.hasRoute<DayEditorRoute>()) {
                            slideOutHorizontally(tween(DAY_EDITOR_SLIDE_DURATION_MILLIS)) { -it }
                        } else {
                            ExitTransition.None
                        }
                    },
                    popEnterTransition = {
                        if (initialState.destination.hasRoute<DayEditorRoute>()) {
                            slideInHorizontally(tween(DAY_EDITOR_SLIDE_DURATION_MILLIS)) { -it }
                        } else {
                            EnterTransition.None
                        }
                    },
                    popExitTransition = { ExitTransition.None },
                ) { entry ->
                    val editor = programEditor(nav, entry, container)
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        ProgramEditorDestination(editor, nav)
                    }
                }
                composable<DayEditorRoute>(
                    enterTransition = {
                        if (initialState.destination.hasRoute<ProgramEditorRoute>()) {
                            slideInHorizontally(tween(DAY_EDITOR_SLIDE_DURATION_MILLIS)) { it }
                        } else {
                            EnterTransition.None
                        }
                    },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = {
                        if (targetState.destination.hasRoute<ProgramEditorRoute>()) {
                            slideOutHorizontally(tween(DAY_EDITOR_SLIDE_DURATION_MILLIS)) { it }
                        } else {
                            ExitTransition.None
                        }
                    },
                ) { entry ->
                    val (dayId) = entry.toRoute<DayEditorRoute>()
                    val editor = programEditor(nav, entry, container)
                    TrainingDayEditorScreen(
                        viewModel = editor,
                        dayId = dayId,
                        onMissingDay = { nav.popBackStack<ProgramEditorRoute>(inclusive = false) },
                        onBack = back,
                        onPickExercise = { replaceId -> nav.navigate(PickExerciseRoute(dayId, replaceId)) },
                    )
                }
                composable<PickExerciseRoute> { entry ->
                    val (dayId, replaceId) = entry.toRoute<PickExerciseRoute>()
                    val editor = programEditor(nav, entry, container)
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
                    val select: (CatalogExercise) -> Unit = { nav.pickExercise(editor, dayId, replaceId, it) }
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
                        onOpenExercise = { nav.navigate(PickExerciseCardRoute(dayId, replaceId, it)) },
                        mode = mode,
                        onSelect = select,
                        onCreate = { nav.navigate(CreateExerciseRoute(dayId, it, replaceId)) },
                        onOpenExerciseVariants = { id, variantIds ->
                            nav.navigate(PickExerciseCardRoute(dayId, replaceId, id, variantIds))
                        },
                    )
                }
                composable<PickExerciseCardRoute> { entry ->
                    val (dayId, replaceId, exerciseId, allowedVariantIds) = entry.toRoute<PickExerciseCardRoute>()
                    val editor = programEditor(nav, entry, container)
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
                    val card = viewModel { ExerciseCardViewModel(exerciseId, container.catalog) }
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
                        onSelect = { nav.pickExercise(editor, dayId, replaceId, it) },
                        allowedVariantIds = allowedVariantIds.toSet(),
                    )
                }
                composable<CreateExerciseRoute> { entry ->
                    val route = entry.toRoute<CreateExerciseRoute>()
                    val editor = programEditor(nav, entry, container)
                    val exercise = viewModel { ExerciseEditorViewModel(container.catalog) }
                    LaunchedEffect(entry) {
                        if (exercise.uiState.value.draft == null && editor.uiState.value.editing) {
                            if (entry.savedStateHandle.get<Boolean>(EDITOR_OPENED) == true) nav.popBackStack()
                            else {
                                exercise.open(route.name)
                                entry.savedStateHandle[EDITOR_OPENED] = true
                            }
                        }
                    }
                    val submitMode = if (route.replaceId != null) {
                        ExerciseEditorSubmitMode.CreateForDayReplace
                    } else {
                        ExerciseEditorSubmitMode.CreateForDayPick
                    }
                    ExerciseEditorDestination(exercise, submitMode, back) {
                        nav.pickExercise(editor, route.dayId, route.replaceId, it)
                    }
                }
            }
            composable<WorkoutRoute> { entry ->
                val id = entry.toRoute<WorkoutRoute>().workoutId
                WorkoutScreen(
                    id = id,
                    activeWorkout = container.activeWorkout,
                    onBack = back,
                    onOpenReplacement = { exerciseId -> nav.navigate(WorkoutReplaceRoute(id, exerciseId)) },
                    onFinished = {
                        if (nav.currentBackStackEntry == entry) {
                            nav.navigate(WorkoutSummaryRoute(id)) {
                                popUpTo(WorkoutRoute(id)) { inclusive = true }
                            }
                        }
                    },
                    catalog = container.catalog,
                )
            }
            composable<WorkoutSummaryRoute> { entry ->
                val id = entry.toRoute<WorkoutSummaryRoute>().workoutId
                val summary = viewModel { WorkoutSummaryViewModel(id, container.workouts) }
                WorkoutSummaryScreen(
                    viewModel = summary,
                    onDone = { nav.popBackStack<HomeRoute>(inclusive = false) },
                )
            }
            composable<WorkoutReplaceRoute> { entry ->
                val (workoutId, exerciseId) = entry.toRoute<WorkoutReplaceRoute>()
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
                        nav.popBackStack(WorkoutRoute(workoutId), inclusive = false)
                    }
                }
                if (session == null || slot == null) {
                    CircularProgressIndicator()
                    return@composable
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
                        nav.navigate(WorkoutReplaceCardRoute(workoutId, exerciseId, catalogExerciseId))
                    },
                    mode = mode,
                    onSelect = { chosen ->
                        container.activeWorkout.replaceExercise(exerciseId, chosen)
                        nav.popBackStack(WorkoutRoute(workoutId), inclusive = false)
                    },
                    onRevertOriginal = slot.originalExercise?.let {
                        {
                            container.activeWorkout.revertExercise(exerciseId)
                            nav.popBackStack(WorkoutRoute(workoutId), inclusive = false)
                        }
                    },
                    onOpenExerciseVariants = { catalogExerciseId, variantIds ->
                        nav.navigate(WorkoutReplaceCardRoute(workoutId, exerciseId, catalogExerciseId, variantIds))
                    },
                )
            }
            composable<WorkoutReplaceCardRoute> { entry ->
                val (workoutId, exerciseId, catalogExerciseId, allowedVariantIds) = entry.toRoute<WorkoutReplaceCardRoute>()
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
                val card = viewModel { ExerciseCardViewModel(catalogExerciseId, container.catalog) }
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
                        nav.popBackStack(WorkoutRoute(workoutId), inclusive = false)
                    },
                    allowedVariantIds = allowedVariantIds.toSet(),
                )
            }
            composable<WorkoutDetailsRoute> { entry ->
                val id = entry.toRoute<WorkoutDetailsRoute>().workoutId
                val details = viewModel { WorkoutDetailsViewModel(id, container.workouts) }
                WorkoutDetailsScreen(id, details, back)
            }
            composable<ReleaseHistoryRoute> { entry ->
                val route = entry.toRoute<ReleaseHistoryRoute>()
                val history = viewModel {
                    ReleaseHistoryViewModel(container.releaseHistory, currentUpdateChannel, route.refreshOnOpen)
                }
                val state by history.uiState.collectAsStateWithLifecycle()
                ReleaseHistoryScreen(state, onBack = back, onRefresh = history::refresh)
            }
            composable<LegalDocumentRoute> { entry ->
                val document = LegalDocument.valueOf(entry.toRoute<LegalDocumentRoute>().document)
                OfflineLegalDocumentScreen(document, onBack = back, onOpenDocument = {
                    nav.navigate(LegalDocumentRoute(it.name))
                })
            }
            composable<AppLicensesRoute> {
                AppLicensesScreen(onBack = back, onOpenNotice = {
                    nav.navigate(LicenseNoticeRoute(it.name)) { launchSingleTop = true }
                })
            }
            composable<LicenseNoticeRoute> { entry ->
                val notice = LicenseNotice.valueOf(entry.toRoute<LicenseNoticeRoute>().notice)
                LicenseNoticeScreen(notice, onBack = back)
            }
            composable<BrowseCatalogRoute> {
                val catalog = viewModel { ExerciseCatalogViewModel(container.catalog) }
                ExerciseCatalogScreen(
                    viewModel = catalog,
                    onBack = back,
                    onOpenExercise = { nav.navigate(ExerciseCardRoute(it)) },
                    onCreate = { nav.navigate(CreateCatalogExerciseRoute(it)) },
                    onOpenExerciseVariants = { id, variantIds ->
                        nav.navigate(ExerciseCardRoute(id, variantIds))
                    },
                )
            }
            composable<CreateCatalogExerciseRoute> { entry ->
                val route = entry.toRoute<CreateCatalogExerciseRoute>()
                val exercise = viewModel { ExerciseEditorViewModel(container.catalog) }
                LaunchedEffect(entry) {
                    if (exercise.uiState.value.draft == null) {
                        if (entry.savedStateHandle.get<Boolean>(EDITOR_OPENED) == true) nav.popBackStack()
                        else {
                            exercise.open(route.name)
                            entry.savedStateHandle[EDITOR_OPENED] = true
                        }
                    }
                }
                ExerciseEditorDestination(
                    editor = exercise,
                    submitMode = ExerciseEditorSubmitMode.CreateFromCatalog,
                    onBack = back,
                ) { saved ->
                    nav.navigate(ExerciseCardRoute(saved.id)) {
                        popUpTo<CreateCatalogExerciseRoute> { inclusive = true }
                    }
                }
            }
            composable<ExerciseCardRoute> { entry ->
                val route = entry.toRoute<ExerciseCardRoute>()
                val card = viewModel { ExerciseCardViewModel(route.exerciseId, container.catalog) }
                ExerciseCardScreen(
                    viewModel = card,
                    mode = ExerciseCardMode.SettingsBrowse,
                    onBack = back,
                    onEdit = { nav.navigate(EditExerciseRoute(it.id)) },
                    allowedVariantIds = route.allowedVariantIds.toSet(),
                )
            }
            composable<EditExerciseRoute> { entry ->
                val id = entry.toRoute<EditExerciseRoute>().exerciseId
                val exercise = viewModel { ExerciseEditorViewModel(container.catalog) }
                LaunchedEffect(entry) {
                    if (exercise.uiState.value.draft != null) return@LaunchedEffect
                    val stored = if (entry.savedStateHandle.get<Boolean>(EDITOR_OPENED) == true) null
                    else container.catalog.allExercises.first().find { it.id == id && it.isCustom }
                    if (stored == null) nav.popBackStack()
                    else {
                        exercise.open(stored)
                        entry.savedStateHandle[EDITOR_OPENED] = true
                    }
                }
                ExerciseEditorDestination(exercise, ExerciseEditorSubmitMode.Edit, back) { nav.popBackStack() }
            }
        }

        BackHandler(enabled = onRoot && selectedTab != RootTab.Home) {
            selectedTab = RootTab.Home
        }
        if (onRoot) {
            val scrollScope = key(selectedTab) { rememberCoroutineScope() }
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
                } else if (tappedTab.scrollState.canScrollBackward) {
                    scrollScope.launch { tappedTab.scrollToTop() }
                }
            }
        }
    }
}

private const val EDITOR_OPENED = "editorOpened"

private fun NavHostController.pickExercise(
    editor: ProgramEditorViewModel,
    dayId: Long,
    replaceId: Long?,
    exercise: CatalogExercise,
) {
    editor.selectExercise(exercise, replaceId)
    popBackStack(DayEditorRoute(dayId), inclusive = false)
}

@Composable
private fun programEditor(
    nav: NavHostController,
    entry: NavBackStackEntry,
    container: AppContainer,
): ProgramEditorViewModel {
    val parent = remember(entry) { nav.getBackStackEntry<ProgramEditorGraph>() }
    val editor = viewModel<ProgramEditorViewModel>(viewModelStoreOwner = parent) {
        ProgramEditorViewModel(container.programs, ::elapsedRealtime, container.workouts)
    }
    LaunchedEffect(entry) {
        if (editor.isEditing) return@LaunchedEffect
        val id = parent.toRoute<ProgramEditorGraph>().programId
        val wasOpened = parent.savedStateHandle.get<Boolean>(EDITOR_OPENED) == true
        val program = if (id == null || wasOpened) null else container.programs.observeProgram(id).first()
        if (wasOpened || (id != null && program == null)) {
            nav.popBackStack<ProgramEditorGraph>(inclusive = true)
        } else {
            editor.openEditor(program)
            parent.savedStateHandle[EDITOR_OPENED] = true
        }
    }
    return editor
}

@Composable
private fun ProgramEditorDestination(editor: ProgramEditorViewModel, nav: NavHostController) {
    val state by editor.uiState.collectAsStateWithLifecycle()
    if (!state.editing) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val exit: () -> Unit = { nav.popBackStack<ProgramEditorGraph>(inclusive = true) }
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
        onEditDay = { nav.navigate(DayEditorRoute(it)) },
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
