package com.fitbuddy.app.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.fitbuddy.R
import kotlinx.serialization.Serializable

// Type-safe routes.
@Serializable data object HomeRoute

/** Workouts tab graph: routines (M4) and the exercise library. */
@Serializable data object WorkoutsGraph
@Serializable data object WorkoutsRoute

/** [muscle] is a [com.fitbuddy.domain.model.MuscleGroup] name to start with. */
@Serializable data class ExerciseLibraryRoute(val muscle: String? = null)
@Serializable data object MuscleExplorerRoute
@Serializable data class ExerciseDetailRoute(val exerciseId: String)
@Serializable data class PlanEditorRoute(val planId: Long)
@Serializable data class WorkoutDayRoute(val dayId: Long)
@Serializable data class ImportWorkoutRoute(val uri: String)

/** [locationId] pre-selects the library's location filter; [NO_LOCATION] means none. */
@Serializable data class ExercisePickerRoute(val dayId: Long, val locationId: Long = NO_LOCATION) {
    companion object {
        const val NO_LOCATION = -1L
    }
}

/** Progress tab graph: overview, all workouts, one workout, one exercise, measurements. */
@Serializable data object ProgressGraph
@Serializable data object ProgressRoute
@Serializable data object HistoryRoute
@Serializable data class HistorySessionRoute(val sessionId: Long)
@Serializable data class ExerciseHistoryRoute(val exerciseId: String)
@Serializable data object MeasurementsRoute

/** Plans tab graph: weekly schedule and the workout generator (M5). */
@Serializable data object PlansGraph
@Serializable data object PlansRoute
@Serializable data object GeneratorRoute

/**
 * The active workout and its picker and summary sit outside the tabs, full screen, so
 * a running workout can be reopened from anywhere and restored straight after a restart.
 */
@Serializable data class ActiveWorkoutRoute(val sessionId: Long)
@Serializable data class SessionSummaryRoute(val sessionId: Long)

/** [replaceSessionExerciseId] and [locationId] use [NONE] when not set. */
@Serializable data class SessionPickerRoute(val sessionId: Long, val replaceSessionExerciseId: Long = NONE, val locationId: Long = NONE) {
    companion object {
        const val NONE = -1L
    }
}

/** The Profile tab is a nested graph so the tab stays selected on its drill-down screens. */
@Serializable data object ProfileGraph
@Serializable data object ProfileRoute
@Serializable data object EditProfileRoute
@Serializable data object LocationsRoute
@Serializable data class LocationEquipmentRoute(val locationId: Long)
@Serializable data object MediaSettingsRoute
@Serializable data object BackupRoute

enum class TopLevelDestination(
    val route: Any,
    @DrawableRes val iconRes: Int,
    @StringRes val labelRes: Int,
) {
    HOME(HomeRoute, R.drawable.ic_nav_home, R.string.nav_home),
    WORKOUTS(WorkoutsGraph, R.drawable.ic_nav_workouts, R.string.nav_workouts),
    PLANS(PlansGraph, R.drawable.ic_nav_plans, R.string.nav_plans),
    PROGRESS(ProgressGraph, R.drawable.ic_nav_progress, R.string.nav_progress),
    PROFILE(ProfileGraph, R.drawable.ic_nav_profile, R.string.nav_profile),
}
