package com.fitbuddy.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fitbuddy.app.appContainer
import com.fitbuddy.feature.backup.BackupScreen
import com.fitbuddy.feature.equipment.LocationEquipmentScreen
import com.fitbuddy.feature.equipment.LocationsScreen
import com.fitbuddy.feature.generator.GeneratorScreen
import com.fitbuddy.feature.home.HomeScreen
import com.fitbuddy.feature.library.ExerciseDetailScreen
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.feature.library.ExerciseLibraryScreen
import com.fitbuddy.feature.library.MuscleExplorerScreen
import com.fitbuddy.feature.onboarding.OnboardingScreen
import com.fitbuddy.feature.planner.ExercisePickerScreen
import com.fitbuddy.feature.planner.PlanEditorScreen
import com.fitbuddy.feature.planner.WorkoutDayScreen
import com.fitbuddy.feature.plans.PlansScreen
import com.fitbuddy.feature.profile.EditProfileScreen
import com.fitbuddy.feature.profile.MediaSettingsScreen
import com.fitbuddy.feature.profile.ProfileScreen
import com.fitbuddy.feature.progress.ExerciseHistoryScreen
import com.fitbuddy.feature.progress.HistoryListScreen
import com.fitbuddy.feature.progress.MeasurementsScreen
import com.fitbuddy.feature.progress.ProgressScreen
import com.fitbuddy.feature.workout.ActiveWorkoutScreen
import com.fitbuddy.feature.workout.HistorySessionScreen
import com.fitbuddy.feature.workout.SessionExercisePickerScreen
import com.fitbuddy.feature.workout.SessionSummaryScreen
import com.fitbuddy.feature.share.ImportWorkoutScreen
import com.fitbuddy.feature.workouts.WorkoutsScreen
import kotlinx.coroutines.flow.map

@Composable
fun FitBuddyApp() {
    val preferences = appContainer().userPreferencesRepository
    val onboardingFlow = remember(preferences) { preferences.preferences.map { it.onboardingCompleted } }
    // null while the (millisecond) DataStore read is in flight; the window background shows meanwhile.
    val onboardingCompleted by onboardingFlow.collectAsStateWithLifecycle(initialValue = null)

    // The Surface sets the default content colour, so text is readable on every screen,
    // including onboarding, which sits outside the Scaffold.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (onboardingCompleted) {
            null -> Box(Modifier.fillMaxSize())
            false -> OnboardingScreen()
            true -> MainScaffold()
        }
    }
}

/** The size of the tab names whatever the text size of the phone. */
private val NAV_LABEL = 12.sp

@Composable
private fun MainScaffold() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val fullScreen = currentDestination?.let { destination ->
        destination.hasRoute(ActiveWorkoutRoute::class) ||
            destination.hasRoute(SessionPickerRoute::class) ||
            destination.hasRoute(SessionSummaryRoute::class)
    } == true

    // After a restart, a workout that was in progress opens straight away. Checked once:
    // after process recreation the back stack, including the workout, is restored anyway.
    val sessionRepository = appContainer().workoutSessionRepository
    var restoreChecked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (restoreChecked) return@LaunchedEffect
        restoreChecked = true
        sessionRepository.activeSessionId()?.let { id ->
            navController.navigate(ActiveWorkoutRoute(id)) { launchSingleTop = true }
        }
    }

    // A shared workout opened from another app shows its import preview.
    val incomingSharedWorkout = appContainer().incomingSharedWorkout
    val incoming by incomingSharedWorkout.collectAsStateWithLifecycle()
    LaunchedEffect(incoming) {
        val uri = incoming ?: return@LaunchedEffect
        incomingSharedWorkout.value = null
        navController.navigate(ImportWorkoutRoute(uri.toString())) { launchSingleTop = true }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (fullScreen) return@Scaffold
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy
                        ?.any { it.hasRoute(destination.route::class) } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navController.navigateToTopLevel(destination) },
                        // The visible label already describes the item for accessibility.
                        icon = { Icon(painterResource(destination.iconRes), contentDescription = null) },
                        // Five names share one line, so they keep their size when the phone uses larger text.
                        label = { Text(stringResource(destination.labelRes), fontSize = NAV_LABEL / LocalDensity.current.fontScale.coerceAtLeast(1f), maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier.testTag("nav_${destination.name.lowercase()}"),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(innerPadding),
            // Tab switches are instant; transitions are reserved for drill-down screens.
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    onOpenLibrary = {
                        navController.navigateToTopLevel(TopLevelDestination.WORKOUTS)
                        navController.navigate(ExerciseLibraryRoute()) { launchSingleTop = true }
                    },
                    onOpenMuscle = {
                        navController.navigateToTopLevel(TopLevelDestination.WORKOUTS)
                        navController.navigate(ExerciseLibraryRoute(it.name)) { launchSingleTop = true }
                    },
                    onOpenMuscleMap = {
                        navController.navigateToTopLevel(TopLevelDestination.WORKOUTS)
                        navController.navigate(MuscleExplorerRoute) { launchSingleTop = true }
                    },
                    onOpenPlans = { navController.navigateToTopLevel(TopLevelDestination.PLANS) },
                    onOpenWorkout = { navController.navigate(ActiveWorkoutRoute(it)) { launchSingleTop = true } },
                    onOpenProgress = { navController.navigateToTopLevel(TopLevelDestination.PROGRESS) },
                )
            }
            navigation<WorkoutsGraph>(startDestination = WorkoutsRoute) {
                composable<WorkoutsRoute> {
                    WorkoutsScreen(
                        onOpenLibrary = { navController.navigate(ExerciseLibraryRoute()) },
                        onOpenMuscle = { navController.navigate(ExerciseLibraryRoute(it.name)) },
                        onOpenMuscleMap = { navController.navigate(MuscleExplorerRoute) },
                        onOpenPlan = { navController.navigate(PlanEditorRoute(it)) },
                        onImport = { navController.navigate(ImportWorkoutRoute(it)) },
                    )
                }
                composable<PlanEditorRoute> { entry ->
                    PlanEditorScreen(
                        planId = entry.toRoute<PlanEditorRoute>().planId,
                        onBack = { navController.popBackStack() },
                        onOpenDay = { navController.navigate(WorkoutDayRoute(it)) },
                        // A duplicate replaces the original on the back stack, so Back returns to the list.
                        onOpenPlan = { navController.navigate(PlanEditorRoute(it)) { popUpTo<WorkoutsRoute>() } },
                    )
                }
                composable<ImportWorkoutRoute> { entry ->
                    ImportWorkoutScreen(
                        uri = entry.toRoute<ImportWorkoutRoute>().uri,
                        onBack = { navController.popBackStack() },
                        onSaved = { planId ->
                            navController.navigate(PlanEditorRoute(planId)) { popUpTo<ImportWorkoutRoute> { inclusive = true } }
                        },
                    )
                }
                composable<WorkoutDayRoute> { entry ->
                    WorkoutDayScreen(
                        dayId = entry.toRoute<WorkoutDayRoute>().dayId,
                        onBack = { navController.popBackStack() },
                        onAddExercise = { locationId ->
                            navController.navigate(
                                ExercisePickerRoute(
                                    entry.toRoute<WorkoutDayRoute>().dayId,
                                    locationId ?: ExercisePickerRoute.NO_LOCATION,
                                ),
                            )
                        },
                        onOpenDay = { navController.navigate(WorkoutDayRoute(it)) { popUpTo<WorkoutDayRoute> { inclusive = true } } },
                        onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                        onStartWorkout = { navController.navigate(ActiveWorkoutRoute(it)) { launchSingleTop = true } },
                    )
                }
                composable<ExercisePickerRoute> { entry ->
                    val route = entry.toRoute<ExercisePickerRoute>()
                    ExercisePickerScreen(
                        dayId = route.dayId,
                        locationId = route.locationId.takeIf { it != ExercisePickerRoute.NO_LOCATION },
                        onDone = { navController.popBackStack() },
                    )
                }
                composable<ExerciseLibraryRoute> { entry ->
                    val muscle = entry.toRoute<ExerciseLibraryRoute>().muscle
                    ExerciseLibraryScreen(
                        onBack = { navController.popBackStack() },
                        onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                        initialMuscle = MuscleGroup.entries.find { it.name == muscle },
                    )
                }
                composable<MuscleExplorerRoute> {
                    MuscleExplorerScreen(
                        onBack = { navController.popBackStack() },
                        onOpenMuscle = { navController.navigate(ExerciseLibraryRoute(it.name)) },
                        onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                    )
                }
                composable<ExerciseDetailRoute> { entry ->
                    ExerciseDetailScreen(
                        exerciseId = entry.toRoute<ExerciseDetailRoute>().exerciseId,
                        onBack = { navController.popBackStack() },
                        onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                        onOpenHistory = { navController.navigate(ExerciseHistoryRoute(it)) },
                        onOpenMuscle = { navController.navigate(ExerciseLibraryRoute(it.name)) },
                    )
                }
            }
            navigation<PlansGraph>(startDestination = PlansRoute) {
                composable<PlansRoute> {
                    PlansScreen(onOpenGenerator = { navController.navigate(GeneratorRoute) })
                }
                composable<GeneratorRoute> {
                    GeneratorScreen(
                        onBack = { navController.popBackStack() },
                        // The saved plan opens in the planner; Plans goes back to the schedule.
                        onSaved = { planId ->
                            navController.popBackStack()
                            navController.navigateToTopLevel(TopLevelDestination.WORKOUTS)
                            navController.navigate(PlanEditorRoute(planId)) { launchSingleTop = true }
                        },
                    )
                }
            }
            composable<ActiveWorkoutRoute> { entry ->
                val sessionId = entry.toRoute<ActiveWorkoutRoute>().sessionId
                ActiveWorkoutScreen(
                    sessionId = sessionId,
                    // Leaving keeps the workout running; Home offers to resume it.
                    onBack = { if (!navController.popBackStack()) navController.navigate(HomeRoute) },
                    onAddExercise = { locationId ->
                        navController.navigate(SessionPickerRoute(sessionId, locationId = locationId ?: SessionPickerRoute.NONE))
                    },
                    onBrowseReplacement = { sessionExerciseId, locationId ->
                        navController.navigate(SessionPickerRoute(sessionId, sessionExerciseId, locationId ?: SessionPickerRoute.NONE))
                    },
                    onFinished = {
                        navController.navigate(SessionSummaryRoute(sessionId)) { popUpTo<ActiveWorkoutRoute> { inclusive = true } }
                    },
                    onDiscarded = { if (!navController.popBackStack()) navController.navigate(HomeRoute) },
                )
            }
            composable<SessionPickerRoute> { entry ->
                val route = entry.toRoute<SessionPickerRoute>()
                SessionExercisePickerScreen(
                    sessionId = route.sessionId,
                    replaceSessionExerciseId = route.replaceSessionExerciseId.takeIf { it != SessionPickerRoute.NONE },
                    locationId = route.locationId.takeIf { it != SessionPickerRoute.NONE },
                    onDone = { navController.popBackStack() },
                )
            }
            composable<SessionSummaryRoute> { entry ->
                SessionSummaryScreen(
                    sessionId = entry.toRoute<SessionSummaryRoute>().sessionId,
                    onDone = { if (!navController.popBackStack()) navController.navigate(HomeRoute) },
                )
            }
            navigation<ProgressGraph>(startDestination = ProgressRoute) {
                composable<ProgressRoute> {
                    ProgressScreen(
                        onOpenHistory = { navController.navigate(HistoryRoute) },
                        onOpenSession = { navController.navigate(HistorySessionRoute(it)) },
                        onOpenExercise = { navController.navigate(ExerciseHistoryRoute(it)) },
                        onOpenMeasurements = { navController.navigate(MeasurementsRoute) },
                        onOpenMuscle = {
                            navController.navigateToTopLevel(TopLevelDestination.WORKOUTS)
                            navController.navigate(ExerciseLibraryRoute(it.name)) { launchSingleTop = true }
                        },
                    )
                }
                composable<HistoryRoute> {
                    HistoryListScreen(onBack = { navController.popBackStack() }, onOpenSession = { navController.navigate(HistorySessionRoute(it)) })
                }
                composable<HistorySessionRoute> { entry ->
                    HistorySessionScreen(
                        sessionId = entry.toRoute<HistorySessionRoute>().sessionId,
                        onBack = { navController.popBackStack() },
                        onOpenExercise = { navController.navigate(ExerciseHistoryRoute(it)) },
                    )
                }
                composable<ExerciseHistoryRoute> { entry ->
                    ExerciseHistoryScreen(
                        exerciseId = entry.toRoute<ExerciseHistoryRoute>().exerciseId,
                        onBack = { navController.popBackStack() },
                        onOpenSession = { navController.navigate(HistorySessionRoute(it)) },
                    )
                }
                composable<MeasurementsRoute> { MeasurementsScreen(onBack = { navController.popBackStack() }) }
            }
            navigation<ProfileGraph>(startDestination = ProfileRoute) {
                composable<ProfileRoute> {
                    ProfileScreen(
                        onEditProfile = { navController.navigate(EditProfileRoute) },
                        onManageLocations = { navController.navigate(LocationsRoute) },
                        onManageMedia = { navController.navigate(MediaSettingsRoute) },
                        onOpenBackup = { navController.navigate(BackupRoute) },
                    )
                }
                composable<EditProfileRoute> {
                    EditProfileScreen(onDone = { navController.popBackStack() })
                }
                composable<LocationsRoute> {
                    LocationsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenLocation = { navController.navigate(LocationEquipmentRoute(it)) },
                    )
                }
                composable<BackupRoute> {
                    BackupScreen(onBack = { navController.popBackStack() })
                }
                composable<MediaSettingsRoute> {
                    MediaSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable<LocationEquipmentRoute> { entry ->
                    LocationEquipmentScreen(
                        locationId = entry.toRoute<LocationEquipmentRoute>().locationId,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        // One back stack entry per tab; tab state is saved and restored when switching.
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
