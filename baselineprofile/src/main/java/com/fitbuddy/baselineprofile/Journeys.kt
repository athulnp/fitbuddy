package com.fitbuddy.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

internal const val PACKAGE = "com.fitbuddy"

private const val TIMEOUT = 5_000L

/** After a fresh install the app opens on onboarding; skipping it keeps the defaults. */
internal fun MacrobenchmarkScope.skipOnboardingIfShown() {
    device.wait(Until.hasObject(By.res(Pattern.compile("onboarding_skip_all|nav_home"))), TIMEOUT)
    device.findObject(By.res("onboarding_skip_all"))?.let { skip ->
        skip.click()
        device.wait(Until.hasObject(By.res("nav_home")), TIMEOUT)
    }
}

internal fun MacrobenchmarkScope.openTab(name: String) {
    device.findObject(By.res("nav_$name")).click()
    device.wait(Until.hasObject(By.res("screen_$name")), TIMEOUT)
}

internal fun MacrobenchmarkScope.openLibrary() {
    openTab("workouts")
    device.findObject(By.text("Open library")).click()
    device.wait(Until.hasObject(By.res("library_list")), TIMEOUT)
}

internal fun MacrobenchmarkScope.flingLibrary() {
    val list = device.findObject(By.res("library_list"))
    // Keep the fling away from the system gesture areas at the edges.
    list.setGestureMargin(device.displayWidth / 5)
    repeat(2) {
        list.fling(Direction.DOWN)
        device.waitForIdle()
    }
    // Back to the top, where the search field sits in the list header.
    repeat(6) {
        if (device.wait(Until.hasObject(By.res("library_search")), 500)) return
        list.fling(Direction.UP)
        device.waitForIdle()
    }
}

/** Search results re-filter as the text changes, so a found row can go stale before the click. */
private fun MacrobenchmarkScope.clickWhenSettled(selector: BySelector) {
    repeat(5) {
        device.waitForIdle()
        try {
            device.wait(Until.findObject(selector), TIMEOUT)?.click() ?: return@repeat
            return
        } catch (_: StaleObjectException) {
            // Try again with the re-filtered list.
        }
    }
    error("Could not click $selector")
}

/** The paths most users take: tabs, library search and scrolling, an exercise, progress. */
internal fun MacrobenchmarkScope.coreJourney() {
    openLibrary()
    flingLibrary()
    device.wait(Until.findObject(By.res("library_search")), TIMEOUT).text = "squat"
    clickWhenSettled(By.res(Pattern.compile("exercise_EX.*")))
    device.wait(Until.hasObject(By.text("Your history with this exercise")), TIMEOUT)
    device.pressBack()
    device.pressBack() // Closes the keyboard or leaves the library.
    openTab("plans")
    openTab("progress")
    device.findObject(By.res("screen_progress"))?.fling(Direction.DOWN)
    openTab("profile")
    openTab("home")
}
