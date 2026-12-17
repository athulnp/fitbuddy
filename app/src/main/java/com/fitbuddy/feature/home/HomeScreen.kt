package com.fitbuddy.feature.home

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.fitbuddy.core.designsystem.component.ActionCard
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.MilestonePlaceholder
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import java.time.LocalTime
import kotlinx.coroutines.flow.map

enum class Greeting(@StringRes val textRes: Int) {
    MORNING(R.string.greeting_morning),
    AFTERNOON(R.string.greeting_afternoon),
    EVENING(R.string.greeting_evening),
}

fun greetingFor(time: LocalTime): Greeting = when (time.hour) {
    in 5..11 -> Greeting.MORNING
    in 12..16 -> Greeting.AFTERNOON
    else -> Greeting.EVENING
}

@Composable
fun HomeScreen(onOpenLibrary: () -> Unit) {
    val profileRepository = appContainer().userProfileRepository
    val nameFlow = remember(profileRepository) { profileRepository.observeProfile().map { it?.displayName } }
    val name by nameFlow.collectAsStateWithLifecycle(initialValue = null)
    HomeContent(name, onOpenLibrary)
}

@Composable
private fun HomeContent(name: String?, onOpenLibrary: () -> Unit) {
    val greeting = stringResource(remember { greetingFor(LocalTime.now()) }.textRes)
    FitBuddyScreen(
        title = if (name == null) greeting else stringResource(R.string.greeting_with_name, greeting, name),
        subtitle = stringResource(R.string.tagline),
        testTag = "screen_home",
    ) {
        item(key = "today") {
            MilestonePlaceholder(
                title = stringResource(R.string.home_today_title),
                description = stringResource(R.string.home_today_description),
                milestone = 6,
            )
        }
        item(key = "weekly") {
            MilestonePlaceholder(
                title = stringResource(R.string.home_weekly_title),
                description = stringResource(R.string.home_weekly_description),
                milestone = 8,
            )
        }
        item(key = "library") {
            ActionCard(
                title = stringResource(R.string.home_library_title),
                description = stringResource(R.string.home_library_description),
                actionLabel = stringResource(R.string.library_open),
                onClick = onOpenLibrary,
                modifier = Modifier.testTag("home_library"),
            )
        }
    }
}

@Preview
@Composable
private fun HomeScreenPreview() {
    FitBuddyTheme { HomeContent(name = "Alex", onOpenLibrary = {}) }
}
