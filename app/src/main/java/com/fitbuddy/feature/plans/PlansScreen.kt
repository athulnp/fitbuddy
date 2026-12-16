package com.fitbuddy.feature.plans

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.fitbuddy.R
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.MilestonePlaceholder

@Composable
fun PlansScreen() {
    FitBuddyScreen(
        title = stringResource(R.string.nav_plans),
        subtitle = stringResource(R.string.plans_subtitle),
        testTag = "screen_plans",
    ) {
        item(key = "schedule") {
            MilestonePlaceholder(
                title = stringResource(R.string.plans_schedule_title),
                description = stringResource(R.string.plans_schedule_description),
                milestone = 4,
            )
        }
        item(key = "generator") {
            MilestonePlaceholder(
                title = stringResource(R.string.plans_generator_title),
                description = stringResource(R.string.plans_generator_description),
                milestone = 5,
            )
        }
    }
}
