package com.fitbuddy.feature.home

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.fitbuddy.R
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.MilestonePlaceholder
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import java.time.LocalTime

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
fun HomeScreen() {
    val greeting = remember { greetingFor(LocalTime.now()) }
    FitBuddyScreen(
        title = stringResource(greeting.textRes),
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
            MilestonePlaceholder(
                title = stringResource(R.string.home_library_title),
                description = stringResource(R.string.home_library_description),
                milestone = 3,
            )
        }
    }
}

@Preview
@Composable
private fun HomeScreenPreview() {
    FitBuddyTheme { HomeScreen() }
}
