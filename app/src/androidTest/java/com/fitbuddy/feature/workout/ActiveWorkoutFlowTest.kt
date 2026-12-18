package com.fitbuddy.feature.workout

import android.Manifest
import android.os.Build
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.domain.model.DayDraft
import com.fitbuddy.domain.model.ExerciseDraft
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.SessionState
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.testing.TestAppState
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActiveWorkoutFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val plans get() = TestAppState.container.workoutPlanRepository
    private val sessions get() = TestAppState.container.workoutSessionRepository

    @Before
    fun setUp() {
        TestAppState.reset(onboardingCompleted = true)
        // The first rest asks for notification permission; the system dialog would cover the app.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        // Push-ups for 2 sets, then a 1-set plank, scheduled for today.
        runBlocking {
            plans.savePlan(
                PlanDraft(
                    "Strength", SplitType.CUSTOM, null,
                    listOf(
                        DayDraft(
                            "Push",
                            listOf(
                                ExerciseDraft("EX001", ExerciseTargets(2, 8, 12, null, 60)),
                                ExerciseDraft("EX051", ExerciseTargets(1, 20, 40, null, 60, Measure.SECONDS)),
                            ),
                        ),
                    ),
                ),
                schedule = mapOf(LocalDate.now().dayOfWeek to 0),
            )
        }
    }

    private fun launch() = composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }

    private fun waitFor(matcher: SemanticsMatcher) = composeRule.waitUntil(timeoutMillis = 10_000) {
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitGone(matcher: SemanticsMatcher) = composeRule.waitUntil(timeoutMillis = 10_000) {
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()
    }

    private fun tagStartsWith(prefix: String) = SemanticsMatcher("tag starts with $prefix") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
    }

    private fun activeSession() = runBlocking { sessions.observeActiveSession().first() }

    private fun startFromHome() {
        launch()
        waitFor(hasTestTag("home_start_today"))
        composeRule.onNodeWithTag("home_start_today").performClick()
        waitFor(hasTestTag("entry_panel"))
    }

    @Test
    fun startFromHomeLogSetsWithRestThenFinishAndSeeTheSummary() {
        startFromHome()
        composeRule.onNodeWithTag("active_exercise_name").assert(hasText("Push-up"))
        composeRule.onNodeWithTag("amount_value").assert(hasText("12"))

        composeRule.onNodeWithTag("active_complete").performClick()
        waitFor(hasTestTag("rest_banner"))
        composeRule.onNodeWithTag("rest_skip").performClick()
        waitGone(hasTestTag("rest_banner"))

        composeRule.onNodeWithTag("amount_minus").performClick()
        composeRule.onNodeWithTag("active_complete").performClick()
        // The exercise is done, so the plank comes up with its timed default.
        waitFor(hasTestTag("active_exercise_name") and hasText("Plank"))
        composeRule.onNodeWithTag("amount_value").assert(hasText("40"))
        composeRule.onNodeWithTag("active_complete").performClick()

        composeRule.waitUntil(10_000) { activeSession()?.exercises?.all { e -> e.sets.all { it.status == SetStatus.COMPLETED } } == true }
        assertEquals(listOf(12, 11, 40), activeSession()!!.exercises.flatMap { e -> e.sets.map { it.actualReps } })

        composeRule.onNodeWithTag("active_finish").performClick()
        composeRule.onNodeWithTag("finish_confirm").performClick()
        waitFor(hasTestTag("screen_summary"))
        composeRule.onNodeWithTag("summary_sets").assert(hasText("3"))
        composeRule.onNodeWithTag("summary_reps").assert(hasText("23"))
        composeRule.onNodeWithTag("summary_seconds").assert(hasText("0:40"))

        composeRule.onNodeWithTag("summary_done").performClick()
        waitFor(hasTestTag("home_start_today"))
        assertEquals(null, activeSession())
    }

    @Test
    fun aWorkoutInProgressIsRestoredWhenTheAppStarts() {
        runBlocking {
            val dayId = plans.observePlans().first().single().days.single().id
            val id = sessions.startFromDay(dayId)
            val firstSet = sessions.observeSession(id).first()!!.exercises[0].sets[0]
            sessions.completeSet(firstSet.id, 10, null, null)
        }
        launch()
        waitFor(hasTestTag("screen_active_workout"))
        waitFor(hasTestTag("entry_panel"))
        composeRule.onNodeWithTag("entry_title").assert(hasText("Set 2 of 2"))
        // Full screen: no bottom navigation on the workout.
        assertEquals(0, composeRule.onAllNodes(hasTestTag("nav_home")).fetchSemanticsNodes().size)
    }

    @Test
    fun pauseHidesTheSetEntryAndReplacingSwapsTheExercise() {
        startFromHome()
        composeRule.onNodeWithTag("active_pause").performClick()
        waitFor(hasTestTag("paused_resume"))
        waitGone(hasTestTag("entry_panel"))
        assertEquals(SessionState.PAUSED, activeSession()!!.state)

        composeRule.onNodeWithTag("paused_resume").performClick()
        waitFor(hasTestTag("entry_panel"))

        composeRule.onNodeWithTag("active_replace").performClick()
        waitFor(tagStartsWith("replace_EX"))
        composeRule.onAllNodes(tagStartsWith("replace_EX")).onFirst().performClick()
        composeRule.waitUntil(10_000) { activeSession()!!.exercises[0].exerciseId != "EX001" }
        val replaced = activeSession()!!.exercises[0]
        assertNotEquals("EX001", replaced.exerciseId)
        composeRule.onNodeWithTag("active_exercise_name").assert(hasText(replaced.exerciseName)).assertIsDisplayed()
    }
}
