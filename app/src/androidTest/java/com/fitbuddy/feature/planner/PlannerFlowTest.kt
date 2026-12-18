package com.fitbuddy.feature.planner

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.testing.TestAppState
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlannerFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        TestAppState.reset(onboardingCompleted = true)
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
    }

    private fun waitFor(matcher: SemanticsMatcher) = composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun createPushPullLegsPlan() {
        composeRule.onNodeWithTag("nav_workouts").performClick()
        composeRule.onNodeWithTag("plan_new").performClick()
        composeRule.onNodeWithTag("new_plan_name").performTextReplacement("Strength")
        composeRule.onNodeWithTag("new_plan_split_PUSH_PULL_LEGS").performClick()
        composeRule.onNodeWithTag("new_plan_create").performClick()
        waitFor(hasTestTag("day_row_Push"))
    }

    private fun plans() = runBlocking { TestAppState.container.workoutPlanRepository.observePlans().first() }

    @Test
    fun buildAWorkoutDayAndEditItsTargets() {
        createPushPullLegsPlan()
        composeRule.onNodeWithText("Push").performClick()
        waitFor(hasTestTag("day_add_exercise"))

        composeRule.onNodeWithTag("day_add_exercise").performClick()
        waitFor(hasTestTag("library_search"))
        composeRule.onNodeWithTag("library_search").performTextInput("dumbbell bench")
        waitFor(hasTestTag("exercise_EX003"))
        composeRule.onNodeWithTag("exercise_EX003").performClick()

        waitFor(hasTestTag("planned_EX003"))
        composeRule.onNodeWithText("Dumbbell bench press").performClick()
        composeRule.onNodeWithTag("sets_plus").performClick()
        composeRule.onNodeWithTag("target_weight").performTextInput("22.5")
        composeRule.onNodeWithTag("targets_save").performClick()

        waitFor(hasText("4 × 8–12 · 22.5 kg · 1 min 30 s rest"))
        val planned = plans().single().days.first().exercises.single()
        assertEquals(4, planned.targets.sets)
        assertEquals(22.5, planned.targets.targetWeightKg!!, 0.001)
    }

    @Test
    fun invalidRepRangeCannotBeSaved() {
        createPushPullLegsPlan()
        val dayId = plans().single().days.first().id
        runBlocking { TestAppState.container.workoutPlanRepository.addExercise(dayId, "EX001", WorkoutRules.defaultTargets) }
        composeRule.onNodeWithText("Push").performClick()
        waitFor(hasTestTag("planned_EX001"))

        composeRule.onNodeWithText("Push-up").performClick()
        composeRule.onNodeWithTag("reps_min").performTextReplacement("20")
        composeRule.onNodeWithText("Reps must be 1–100", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("targets_save").assertIsNotEnabled()
    }

    @Test
    fun duplicateAndDeleteAPlan() {
        createPushPullLegsPlan()
        composeRule.onNodeWithTag("plan_duplicate").performClick()
        composeRule.waitUntil(5_000) { plans().size == 2 }
        waitFor(hasTestTag("plan_name"))
        composeRule.onNodeWithTag("plan_name").assertIsDisplayed()

        composeRule.onNodeWithTag("plan_delete").performClick()
        composeRule.onNodeWithTag("confirm_delete").performClick()
        waitFor(hasTestTag("screen_workouts"))
        composeRule.waitUntil(5_000) { plans().size == 1 }
        assertEquals("Strength", plans().single().name)
    }

    @Test
    fun scheduleADayOnThePlansTab() {
        createPushPullLegsPlan()
        composeRule.onNodeWithTag("nav_plans").performClick()
        waitFor(hasTestTag("schedule_MONDAY"))
        composeRule.onNodeWithTag("schedule_MONDAY").performClick()
        waitFor(hasTestTag("pick_Pull"))
        composeRule.onNodeWithTag("pick_Pull").performClick()

        waitFor(hasText("Strength · Pull"))
        val pullId = plans().single().days.first { it.name == "Pull" }.id
        val schedule = runBlocking { TestAppState.container.workoutPlanRepository.observeSchedule().first() }
        assertEquals(mapOf(DayOfWeek.MONDAY to pullId), schedule)
    }
}
