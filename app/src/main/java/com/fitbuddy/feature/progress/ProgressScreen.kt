package com.fitbuddy.feature.progress

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.fitbuddy.R
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.MilestonePlaceholder

@Composable
fun ProgressScreen() {
    FitBuddyScreen(
        title = stringResource(R.string.nav_progress),
        subtitle = stringResource(R.string.progress_subtitle),
        testTag = "screen_progress",
    ) {
        item(key = "history") {
            MilestonePlaceholder(
                title = stringResource(R.string.progress_history_title),
                description = stringResource(R.string.progress_history_description),
                milestone = 8,
            )
        }
    }
}
