package com.fitbuddy.feature.workouts

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.fitbuddy.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.fitbuddy.core.designsystem.component.ActionCard
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.MilestonePlaceholder

@Composable
fun WorkoutsScreen(onOpenLibrary: () -> Unit) {
    FitBuddyScreen(
        title = stringResource(R.string.nav_workouts),
        subtitle = stringResource(R.string.workouts_subtitle),
        testTag = "screen_workouts",
    ) {
        item(key = "templates") {
            MilestonePlaceholder(
                title = stringResource(R.string.workouts_templates_title),
                description = stringResource(R.string.workouts_templates_description),
                milestone = 4,
            )
        }
        item(key = "library") {
            ActionCard(
                title = stringResource(R.string.home_library_title),
                description = stringResource(R.string.home_library_description),
                actionLabel = stringResource(R.string.library_open),
                onClick = onOpenLibrary,
                modifier = Modifier.testTag("workouts_library"),
            )
        }
    }
}
