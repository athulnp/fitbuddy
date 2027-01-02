package com.fitbuddy.feature.progress

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.RecordType
import com.fitbuddy.testing.TestAppState
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sessions get() = TestAppState.container.workoutSessionRepository
    private var lastWorkoutId = 0L

    /** Finishes a one-exercise bench press workout with the given sets (reps to kg). */
    private suspend fun benchWorkout(vararg sets: Pair<Int, Double>): Long {
        val id = sessions.startEmpty()
        sessions.addExercise(id, "EX004")
        val planned = sessions.observeSession(id).first()!!.exercises.single().sets
        planned.zip(sets).forEach { (set, values) -> sessions.completeSet(set.id, values.first, values.second, null) }
        planned.drop(sets.size).forEach { sessions.removeSet(it.id) }
        sessions.finish(id)
        Thread.sleep(5) // Distinct start times, so the order is unambiguous.
        return id
    }

    @Before
    fun setUp() {
        TestAppState.reset(onboardingCompleted = true)
        runBlocking {
            benchWorkout(10 to 60.0, 8 to 65.0)
            lastWorkoutId = benchWorkout(6 to 70.0, 10 to 60.0)
        }
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
        composeRule.onNodeWithTag("nav_progress").performClick()
        waitFor(hasTestTag("progress_week"))
    }

    private fun waitFor(matcher: SemanticsMatcher) = composeRule.waitUntil(timeoutMillis = 10_000) {
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun overviewShowsTheWeekRecordsAndTheCalendarLeadsToTheWorkout() {
        composeRule.onNodeWithTag("progress_week_line").assert(hasText("2 workouts", substring = true))

        composeRule.onNodeWithTag("screen_progress").performScrollToNode(hasTestTag("progress_records"))
        val record = runBlocking { TestAppState.container.historyRepository.observeRecords().first() }.single()
        assertEquals(RecordType.HEAVIEST_WEIGHT, record.type)
        composeRule.onNodeWithTag("record_${record.id}").assertIsDisplayed()

        composeRule.onNodeWithTag("screen_progress").performScrollToNode(hasTestTag("progress_calendar"))
        composeRule.onNodeWithTag("day_${LocalDate.now()}").performClick()
        composeRule.onNodeWithTag("screen_progress").performScrollToNode(hasTestTag("progress_day"))
        // The same workout can be loaded further down too, under recent workouts.
        composeRule.onNode(hasTestTag("history_session_$lastWorkoutId") and hasAnyAncestor(hasTestTag("progress_day")), useUnmergedTree = true).performClick()

        waitFor(hasTestTag("screen_history_session"))
        waitFor(hasTestTag("summary_record_HEAVIEST_WEIGHT"))
        composeRule.onNodeWithTag("summary_exercise_EX004").performClick()
        waitFor(hasTestTag("screen_exercise_history"))
        waitFor(hasTestTag("exercise_change"))
        composeRule.onNodeWithTag("exercise_change").assert(hasText("Up 5 kg since last time"))
    }

    @Test
    fun theMuscleMapCountsThisWeeksSetsAndOpensExercisesForAMuscle() {
        composeRule.onNodeWithTag("screen_progress").performScrollToNode(hasTestTag("progress_muscles_missing"))
        composeRule.onNodeWithText("Chest · 4 sets").assertIsDisplayed()
        composeRule.onNodeWithTag("progress_muscles_missing").assert(hasText("Calves", substring = true))
        composeRule.onNodeWithTag("muscle_CHEST").performClick()
        waitFor(hasTestTag("library_list"))
    }

    @Test
    fun addingABodyWeightEntryShowsItInTheChart() {
        composeRule.onNodeWithTag("screen_progress").performScrollToNode(hasTestTag("progress_measurements"))
        composeRule.onNodeWithTag("progress_measurements").performClick()
        waitFor(hasTestTag("measurement_add"))
        composeRule.onNodeWithTag("measurement_add").performClick()
        composeRule.onNodeWithTag("measurement_value").performTextInput("3")
        composeRule.onNodeWithTag("measurement_save").performClick()
        // Out of range: the dialog stays open with an explanation.
        composeRule.onNodeWithText("That value is outside the usual range.").assertIsDisplayed()

        composeRule.onNodeWithTag("measurement_value").performTextInput("1.5") // "31.5"
        composeRule.onNodeWithTag("measurement_save").performClick()
        waitFor(hasTestTag("measurement_chart"))
        val saved = runBlocking { TestAppState.container.measurementRepository.observe(MeasurementType.BODY_WEIGHT).first() }
        assertEquals(31.5, saved.single().value, 0.001)
    }
}
