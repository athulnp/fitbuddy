package com.fitbuddy.feature.generator

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.testing.TestAppState
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GeneratorFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        TestAppState.reset(onboardingCompleted = true)
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
    }

    private fun waitFor(matcher: SemanticsMatcher) = composeRule.waitUntil(timeoutMillis = 10_000) {
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tagStartsWith(prefix: String) = SemanticsMatcher("tag starts with $prefix") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
    }

    private fun openGeneratorAndGenerate() {
        composeRule.onNodeWithTag("nav_plans").performClick()
        composeRule.onNodeWithTag("screen_plans").performScrollToNode(hasTestTag("plans_generator"))
        composeRule.onNodeWithTag("plans_generator").performClick()
        waitFor(hasTestTag("generator_list")) // The button itself is below the fold and composed only on scroll.
        composeRule.onNodeWithTag("generator_list").performScrollToNode(hasTestTag("gen_generate"))
        composeRule.onNodeWithTag("gen_generate").performClick()
        waitFor(hasTestTag("gen_why"))
    }

    private fun plans() = runBlocking { TestAppState.container.workoutPlanRepository.observePlans().first() }

    @Test
    fun generateWithoutAProfileExplainsGapsAndSavesAnEditablePlanAndSchedule() {
        openGeneratorAndGenerate()
        // No profile or locations: a bodyweight beginner plan, which cannot train biceps.
        composeRule.onNodeWithTag("gen_why").assertIsDisplayed()
        composeRule.onNodeWithTag("generator_list").performScrollToNode(hasTestTag("gen_warnings"))
        composeRule.onNodeWithTag("generator_list").performScrollToNode(hasTestTag("gen_save"))
        composeRule.onNodeWithTag("gen_save").performClick()

        waitFor(hasTestTag("screen_plan"))
        val plan = plans().single()
        assertEquals(listOf("Full body A", "Full body B"), plan.days.map { it.name })
        assertTrue(plan.days.all { it.exercises.isNotEmpty() })
        val schedule = runBlocking { TestAppState.container.workoutPlanRepository.observeSchedule().first() }
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), schedule.keys)
    }

    @Test
    fun excludingAnExerciseReplacesItAtAGym() {
        runBlocking {
            TestAppState.container.locationRepository.addLocation(NewLocation(LocationType.GYM, "Gym", setOf("dumbbells", "bench", "cable_machine")))
        }
        openGeneratorAndGenerate()
        composeRule.onNodeWithTag("generator_list").performScrollToNode(hasTestTag("gen_day_0"))
        val excludeTag = composeRule.onAllNodes(tagStartsWith("gen_exclude_")).onFirst()
            .fetchSemanticsNode().config[SemanticsProperties.TestTag]
        val exerciseId = excludeTag.removePrefix("gen_exclude_")
        composeRule.onNodeWithTag(excludeTag).performClick()

        composeRule.waitUntil(10_000) { composeRule.onAllNodes(hasTestTag("gen_exercise_$exerciseId")).fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithTag("generator_list").performScrollToNode(hasTestTag("gen_clear_excluded"))
        composeRule.onNodeWithTag("generator_list").performScrollToNode(hasTestTag("gen_save"))
        composeRule.onNodeWithTag("gen_save").performClick()
        waitFor(hasTestTag("screen_plan"))
        assertTrue(plans().single().days.flatMap { it.exercises }.none { it.exerciseId == exerciseId })
    }
}
