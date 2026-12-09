package com.delaynore.fitty.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navigation
import androidx.navigation.toRoute
import com.delaynore.fitty.AppContainer
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.domain.DayReplacePreview
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyConfirmationSheet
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
import com.delaynore.fitty.ui.settings.SettingsScreen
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

internal sealed interface TabRoute

// Serialization looks up object instances reflectively on the JVM.
@Serializable internal object HomeRoute : TabRoute
@Serializable internal object ProgramsRoute
@Serializable private data class ProgramEditorGraph(val programId: Long? = null)
@Serializable internal object ProgramEditorRoute
@Serializable private data class DayEditorRoute(val dayId: Long)
// Exercise picking routes repeat flat dayId and replaceId fields: a nested @Serializable argument
// would need a custom NavType. pickExercise keeps the shared selection logic in one place.
@Serializable private data class PickExerciseRoute(val dayId: Long, val replaceId: Long? = null)
@Serializable private data class PickExerciseCardRoute(val dayId: Long, val replaceId: Long?, val exerciseId: String)
@Serializable private data class CreateExerciseRoute(val dayId: Long, val name: String, val replaceId: Long?)
@Serializable private data class WorkoutRoute(val workoutId: Long)
@Serializable private data class WorkoutSummaryRoute(val workoutId: Long)
@Serializable private data class WorkoutReplaceRoute(val workoutId: Long, val exerciseId: Long)
@Serializable private data class WorkoutReplaceCardRoute(
    val workoutId: Long,
    val exerciseId: Long,
    val catalogExerciseId: String,
)
@Serializable internal object HistoryRoute : TabRoute
@Serializable private data class WorkoutDetailsRoute(val workoutId: Long)
@Serializable internal object SettingsRoute : TabRoute
@Serializable internal object BrowseCatalogRoute
@Serializable private data class CreateCatalogExerciseRoute(val name: String = "")
@Serializable private data class ExerciseCardRoute(val exerciseId: String)
@Serializable private data class EditExerciseRoute(val exerciseId: String)

private data class BottomTab(val route: TabRoute, val label: String, val icon: FittyIcon)

private val bottomTabs = listOf(
    BottomTab(HomeRoute, "Главная", FittyIcon.Home),
    BottomTab(HistoryRoute, "История", FittyIcon.History),
    BottomTab(SettingsRoute, "Настройки", FittyIcon.Settings),
)

private val TabBarHeight = 64.dp
private val TabBarBottomMargin = 12.dp
private val TabBarContentPadding = TabBarHeight + TabBarBottomMargin

internal data class WorkoutDeepLink(
    val workoutId: Long,
    val exerciseId: Long? = null,
)

@Composable
internal fun FittyNavigation(
    container: AppContainer,
    deepLink: WorkoutDeepLink? = null,
    onConsumeDeepLink: (WorkoutDeepLink) -> Unit = {},
) {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val selected = current?.destination
    val back: () -> Unit = { nav.popBackStack() }
    val homeScroll = rememberScrollState()
    val historyListState = rememberLazyListState()
    val settingsScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    UpdateInstallerEffect(container.updates, container.updateInstaller) {
        selected?.hasRoute<SettingsRoute>() == true
    }

    val currentOnConsumeDeepLink by rememberUpdatedState(onConsumeDeepLink)
    val graphReady = selected != null
    LaunchedEffect(deepLink, graphReady) {
        val link = deepLink ?: return@LaunchedEffect
        if (!graphReady) return@LaunchedEffect
        container.activeWorkout.open(link.workoutId)
        link.exerciseId?.let { container.activeWorkout.focusExerciseById(link.workoutId, it) }
        val alreadyOnWorkout = nav.currentBackStackEntry?.destination?.hasRoute<WorkoutRoute>() == true
        if (!alreadyOnWorkout) {
            nav.navigate(WorkoutRoute(link.workoutId)) {
                popUpTo<HomeRoute> { inclusive = false }
                launchSingleTop = true
            }
        }
        currentOnConsumeDeepLink(link)
    }

    val windowPadding = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.ime).asPaddingValues()
    Box(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                val home = viewModel {
                    HomeViewModel(
                        programs = container.programs,
                        workouts = container.workouts,
                        activeWorkout = container.activeWorkout,
                        preferencesStore = container.workoutPreferences,
                        onWorkoutCancelled = container.activeWorkout::clear,
                    )
                }
                HomeScreen(
                    viewModel = home,
                    onCreateProgram = { nav.navigate(ProgramEditorGraph()) },
                    onPrograms = { nav.navigate(ProgramsRoute) },
                    onWorkout = { nav.navigate(WorkoutRoute(it)) },
                    scrollState = homeScroll,
                    bottomContentPadding = TabBarContentPadding,
                )
            }
            composable<ProgramsRoute> {
                val programs = viewModel { ProgramsViewModel(container.programs, container.workouts) }
                ProgramsScreen(
                    viewModel = programs,
                    onBack = back,
                    onCreate = { nav.navigate(ProgramEditorGraph()) },
                    onOpenProgram = { nav.navigate(ProgramEditorGraph(it)) },
                    onSelected = { nav.popBackStack<HomeRoute>(inclusive = false) },
                )
            }
            navigation<ProgramEditorGraph>(startDestination = ProgramEditorRoute) {
                composable<ProgramEditorRoute> { entry ->
                    val editor = programEditor(nav, entry, container)
                    ProgramEditorDestination(editor, nav)
                }
                composable<DayEditorRoute> { entry ->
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
                    val catalog = viewModel { ExerciseCatalogViewModel(container.catalog) }
                    val select: (CatalogExercise) -> Unit = { nav.pickExercise(editor, dayId, replaceId, it) }
                    val mode = if (replaceId != null) {
                        ExerciseCatalogMode.DayReplace(
                            currentExerciseName = replaceSlot?.name.orEmpty(),
                            excludeCatalogExerciseId = replaceSlot?.catalogExerciseId,
                            inDayExerciseIds = inDayExerciseIds,
                        )
                    } else {
                        ExerciseCatalogMode.DayPick(inDayExerciseIds = inDayExerciseIds)
                    }
                    ExerciseCatalogScreen(
                        viewModel = catalog,
                        onBack = back,
                        onOpenExercise = { nav.navigate(PickExerciseCardRoute(dayId, replaceId, it)) },
                        mode = mode,
                        onSelect = select,
                        onCreate = { nav.navigate(CreateExerciseRoute(dayId, it, replaceId)) },
                    )
                }
                composable<PickExerciseCardRoute> { entry ->
                    val (dayId, replaceId, exerciseId) = entry.toRoute<PickExerciseCardRoute>()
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
                        ExerciseCardMode.DayReplace(alreadyInDay = alreadyInDay, preview = preview)
                    } else {
                        ExerciseCardMode.DayPick(alreadyInDay = alreadyInDay)
                    }
                    ExerciseCardScreen(
                        viewModel = card,
                        mode = mode,
                        onBack = back,
                        onSelect = { nav.pickExercise(editor, dayId, replaceId, it) },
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
                val catalog = viewModel { ExerciseCatalogViewModel(container.catalog) }
                val mode = ExerciseCatalogMode.WorkoutReplace(
                    currentExerciseName = slot.name,
                    currentExerciseType = slot.type,
                    excludeCatalogExerciseId = slot.catalogExerciseId,
                    inWorkoutExerciseIds = inWorkoutExerciseIds,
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
                )
            }
            composable<WorkoutReplaceCardRoute> { entry ->
                val (workoutId, exerciseId, catalogExerciseId) = entry.toRoute<WorkoutReplaceCardRoute>()
                val workoutState by container.activeWorkout.uiState.collectAsStateWithLifecycle()
                val session = workoutState.session?.takeIf { it.summary.id == workoutId }
                val alreadyInWorkout = remember(session, exerciseId, catalogExerciseId) {
                    session?.exercises?.any {
                        it.id != exerciseId && it.catalogExerciseId == catalogExerciseId
                    } == true
                }
                val card = viewModel { ExerciseCardViewModel(catalogExerciseId, container.catalog) }
                ExerciseCardScreen(
                    viewModel = card,
                    mode = ExerciseCardMode.WorkoutReplace(alreadyInWorkout = alreadyInWorkout),
                    onBack = back,
                    onSelect = { chosen ->
                        container.activeWorkout.replaceExercise(exerciseId, chosen)
                        nav.popBackStack(WorkoutRoute(workoutId), inclusive = false)
                    },
                )
            }
            composable<HistoryRoute> {
                val history = viewModel { HistoryViewModel(container.workouts) }
                HistoryScreen(history, listState = historyListState, bottomContentPadding = TabBarContentPadding) {
                    nav.navigate(WorkoutDetailsRoute(it))
                }
            }
            composable<WorkoutDetailsRoute> { entry ->
                val id = entry.toRoute<WorkoutDetailsRoute>().workoutId
                val details = viewModel { WorkoutDetailsViewModel(id, container.workouts) }
                WorkoutDetailsScreen(id, details, back)
            }
            composable<SettingsRoute> {
                val settings = viewModel {
                    SettingsViewModel(
                        container.workoutPreferences,
                        container.updates,
                        container.timerSignalPlayer,
                    )
                }
                SettingsScreen(
                    viewModel = settings,
                    onBrowseExercises = { nav.navigate(BrowseCatalogRoute) },
                    scrollState = settingsScroll,
                    bottomContentPadding = TabBarContentPadding,
                )
            }
            composable<BrowseCatalogRoute> {
                val catalog = viewModel { ExerciseCatalogViewModel(container.catalog) }
                ExerciseCatalogScreen(
                    viewModel = catalog,
                    onBack = back,
                    onOpenExercise = { nav.navigate(ExerciseCardRoute(it)) },
                    onCreate = { nav.navigate(CreateCatalogExerciseRoute(it)) },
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
                val id = entry.toRoute<ExerciseCardRoute>().exerciseId
                val card = viewModel { ExerciseCardViewModel(id, container.catalog) }
                ExerciseCardScreen(
                    viewModel = card,
                    mode = ExerciseCardMode.SettingsBrowse,
                    onBack = back,
                    onEdit = { nav.navigate(EditExerciseRoute(it.id)) },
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

        val activeTab = bottomTabs.firstOrNull { selected?.hasRoute(it.route::class) == true }
        if (activeTab != null) {
            val scrollState = when (activeTab.route) {
                HomeRoute -> homeScroll
                HistoryRoute -> historyListState
                SettingsRoute -> settingsScroll
            }
            TabBar(
                selected = activeTab.route,
                scrollState = scrollState,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { route ->
                if (route == activeTab.route) {
                    scope.launch {
                        when (route) {
                            HomeRoute -> if (homeScroll.value > 0) homeScroll.animateScrollTo(0)
                            HistoryRoute -> if (
                                historyListState.firstVisibleItemIndex > 0 ||
                                historyListState.firstVisibleItemScrollOffset > 0
                            ) {
                                historyListState.animateScrollToItem(0)
                            }
                            SettingsRoute -> if (settingsScroll.value > 0) settingsScroll.animateScrollTo(0)
                        }
                    }
                } else {
                    nav.selectTab(route)
                }
            }
        }
    }
}

private const val EDITOR_OPENED = "editorOpened"

private fun NavHostController.selectTab(route: TabRoute) {
    if (currentDestination?.hasRoute(route::class) == true) return
    navigate(route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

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
        CircularProgressIndicator()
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

@Composable
private fun TabBar(
    selected: TabRoute,
    scrollState: ScrollableState,
    modifier: Modifier = Modifier,
    onSelect: (TabRoute) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val currentOnSelect by rememberUpdatedState(onSelect)
    val layoutDirection = LocalLayoutDirection.current
    Row(
        modifier = modifier
            .padding(start = 16.dp, end = 16.dp, bottom = TabBarBottomMargin)
            .fillMaxWidth()
            .height(TabBarHeight)
            .testTag("bottom-nav-bar")
            .clip(CircleShape)
            .background(colors.surfaceContainer.copy(alpha = 0.64f))
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.72f), CircleShape)
            .scrollable(state = scrollState, orientation = Orientation.Vertical, reverseDirection = true)
            .pointerInput(selected, layoutDirection) {
                var dragDistance = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragDistance = 0f },
                    onHorizontalDrag = { _, amount -> dragDistance += amount },
                    onDragEnd = {
                        if (kotlin.math.abs(dragDistance) >= 24.dp.toPx()) {
                            val wentLeft = dragDistance < 0
                            val forward = wentLeft == (layoutDirection == LayoutDirection.Ltr)
                            val index = bottomTabs.indexOfFirst { it.route == selected }
                            bottomTabs.getOrNull(index + if (forward) 1 else -1)?.let {
                                currentOnSelect(it.route)
                            }
                        }
                    },
                )
            }
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        bottomTabs.forEach { tab ->
            val active = tab.route == selected
            val selection = updateTransition(active, label = "Tab selection")
            val weight by selection.animateFloat(label = "Tab width") { if (it) 2f else 1f }
            val containerColor by selection.animateColor(label = "Tab background") {
                colors.primary.copy(alpha = if (it) 0.88f else 0f)
            }
            val contentColor by selection.animateColor(label = "Tab content") {
                if (it) colors.onPrimary else colors.onSurfaceVariant
            }
            val horizontalPadding by selection.animateDp(label = "Tab padding") {
                if (it) 18.dp else 12.dp
            }
            Box(
                modifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab.route) })
                    .semantics { contentDescription = tab.label },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .widthIn(min = 48.dp)
                        .background(containerColor, CircleShape)
                        .padding(horizontal = horizontalPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompositionLocalProvider(LocalContentColor provides contentColor) {
                        FittyGlyph(tab.icon)
                        selection.AnimatedVisibility(
                            visible = { it },
                            enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                        ) {
                            Text(
                                text = tab.label,
                                modifier = Modifier.padding(start = 6.dp).clearAndSetSemantics {},
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
