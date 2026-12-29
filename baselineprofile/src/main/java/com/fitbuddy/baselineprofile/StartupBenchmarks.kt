package com.fitbuddy.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Startup time to the first frame of Home, with and without the Baseline Profile.
 * Comparing the two shows what the profile is worth; on an emulator the absolute
 * numbers are only indicative.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun coldStartupWithoutProfile() = startup(StartupMode.COLD, CompilationMode.None())

    @Test
    fun coldStartupWithProfile() = startup(StartupMode.COLD, CompilationMode.Partial(BaselineProfileMode.Require))

    @Test
    fun warmStartupWithProfile() = startup(StartupMode.WARM, CompilationMode.Partial(BaselineProfileMode.Require))

    private fun startup(mode: StartupMode, compilation: CompilationMode) = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilation,
        startupMode = mode,
        iterations = 10,
        setupBlock = {
            // Measure the everyday launch to Home, not the one-time onboarding.
            pressHome()
            startActivityAndWait()
            skipOnboardingIfShown()
            pressHome()
        },
    ) {
        startActivityAndWait()
    }
}
