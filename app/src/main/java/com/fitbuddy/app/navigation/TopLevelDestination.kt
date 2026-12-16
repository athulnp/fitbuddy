package com.fitbuddy.app.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.fitbuddy.R
import kotlinx.serialization.Serializable

// Type-safe routes. Nested destinations (exercise detail, active workout, ...) are added
// beside these in later milestones.
@Serializable data object HomeRoute
@Serializable data object WorkoutsRoute
@Serializable data object PlansRoute
@Serializable data object ProgressRoute
@Serializable data object ProfileRoute

enum class TopLevelDestination(
    val route: Any,
    @DrawableRes val iconRes: Int,
    @StringRes val labelRes: Int,
) {
    HOME(HomeRoute, R.drawable.ic_nav_home, R.string.nav_home),
    WORKOUTS(WorkoutsRoute, R.drawable.ic_nav_workouts, R.string.nav_workouts),
    PLANS(PlansRoute, R.drawable.ic_nav_plans, R.string.nav_plans),
    PROGRESS(ProgressRoute, R.drawable.ic_nav_progress, R.string.nav_progress),
    PROFILE(ProfileRoute, R.drawable.ic_nav_profile, R.string.nav_profile),
}
