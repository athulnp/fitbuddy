package com.fitbuddy.feature.library

import com.fitbuddy.domain.model.MuscleGroup
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.testing.TestAppState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExerciseLibraryTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val exercises by lazy { runBlocking { TestAppState.container.exerciseRepository.observeExercises().first() } }

    /** Every exercise ships with a clip, so one has its clip taken away: any with a name that finds nothing else. */
    private val withoutVideo by lazy {
        exercises.first { one -> exercises.none { it.id != one.id && it.name.contains(one.name, ignoreCase = true) } }
    }

    @Before
    fun setUp() {
        TestAppState.reset(onboardingCompleted = true)
        TestAppState.container.bundledDemos.overrides = mapOf(withoutVideo.id to null)
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
    }

    @After
    fun tearDown() {
        TestAppState.container.bundledDemos.overrides = emptyMap()
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForCount(count: Int) = composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(hasTestTag("library_count") and hasText(if (count == 1) "1 exercise" else "$count exercises")).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openLibraryFromWorkouts() {
        composeRule.onNodeWithTag("nav_workouts").performClick()
        composeRule.onNodeWithTag("workouts_library").performClick()
        waitForCount(exercises.size)
    }

    private fun openGobletSquat() {
        openLibraryFromWorkouts()
        composeRule.onNodeWithTag("library_search").performTextInput("goblet")
        waitForCount(1)
        composeRule.onNodeWithTag("exercise_EX035").performClick()
        waitForTag("exercise_content")
    }

    @Test
    fun searchingAndOpeningAnExerciseShowsItsDetails() {
        openGobletSquat()

        composeRule.onNodeWithText("Goblet squat").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_workouts").assertIsSelected()
        composeRule.onNodeWithTag("exercise_content").performScrollToNode(hasText("How to do it"))
        composeRule.onNodeWithText("How to do it").assertIsDisplayed()
    }

    @Test
    fun alternativeOpensAnotherExerciseAndBackReturns() {
        openGobletSquat()
        composeRule.onNodeWithTag("exercise_content").performScrollToNode(hasTestTag("alternative_EX034"))
        composeRule.onNodeWithTag("alternative_EX034").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Bodyweight squat") and hasTestTag("alternative_EX034").not())
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Bodyweight squat lists Goblet squat as an alternative; Goblet squat's own page does not.
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("alternative_EX035")).fetchSemanticsNodes().isEmpty()
        }
        // Back restores Goblet squat's page at its previous scroll position, by its alternatives.
        composeRule.onNodeWithTag("alternative_EX034").assertIsDisplayed()
    }

    @Test
    fun locationFilterShowsOnlyWhatTheLocationSupports() {
        val id = runBlocking {
            TestAppState.container.locationRepository.addLocation(NewLocation(LocationType.OUTDOOR, "Park", emptySet()))
        }
        val bodyweightCount = exercises.count { it.isBodyweight }

        openLibraryFromWorkouts()
        composeRule.onNodeWithTag("library_filters").performClick()
        composeRule.onNodeWithTag("filter_location_$id").performClick()

        waitForCount(bodyweightCount)
        composeRule.onNodeWithTag("library_apply").performClick()
        composeRule.onNodeWithTag("library_filters").assertTextEquals("Filters (1)")
    }

    @Test
    fun anExerciseWithoutAVideoIsListedToo() {
        openLibraryFromWorkouts()
        composeRule.onNodeWithTag("library_search").performTextInput(withoutVideo.name)
        waitForCount(1)
        composeRule.onNodeWithTag("exercise_${withoutVideo.id}").assertIsDisplayed()
    }

    @Test
    fun aMuscleChipShowsItsExercisesAndThenThoseThatAlsoWorkIt() {
        openLibraryFromWorkouts()
        composeRule.onNodeWithTag("library_muscles").performScrollToNode(hasTestTag("filter_muscle_FOREARMS"))
        composeRule.onNodeWithTag("filter_muscle_FOREARMS").performClick()
        waitForCount(exercises.count { MuscleGroup.FOREARMS in it.primaryMuscles })
        composeRule.onNodeWithTag("library_list").performScrollToNode(hasTestTag("library_also_works"))

        composeRule.onNodeWithTag("library_muscles").performScrollToNode(hasTestTag("filter_muscle_all"))
        composeRule.onNodeWithTag("filter_muscle_all").performClick()
        waitForCount(exercises.size)
    }

    @Test
    fun tappingAMuscleOnTheBodyMapLeadsToItsExercises() {
        composeRule.onNodeWithTag("nav_workouts").performClick()
        composeRule.onNodeWithTag("open_muscle_map").performClick()
        waitForTag("explore_body")
        // The middle of the chest, on the figure itself.
        composeRule.onNodeWithTag("explore_body").performTouchInput { click(Offset(width * 0.38f, height * 0.23f)) }
        composeRule.onNodeWithTag("muscle_panel_name").assertTextEquals("Chest")

        composeRule.onNodeWithTag("side_back").performClick()
        composeRule.onNodeWithTag("explore_GLUTES").performClick()
        composeRule.onNodeWithTag("muscle_panel_name").assertTextEquals("Glutes")
        composeRule.onNodeWithTag("muscle_see_all").performScrollTo().performClick()
        waitForCount(exercises.count { MuscleGroup.GLUTES in it.primaryMuscles })
    }

    @Test
    fun aMuscleOnAnExercisePageOpensMoreExercisesForIt() {
        openGobletSquat()
        composeRule.onNodeWithTag("exercise_content").performScrollToNode(hasTestTag("muscles_card"))
        composeRule.onNodeWithTag("muscle_QUADRICEPS").performScrollTo().performClick()
        waitForCount(exercises.count { MuscleGroup.QUADRICEPS in it.primaryMuscles })
    }

    @Test
    fun noMatchesShowsAnEmptyStateThatClearsEverything() {
        openLibraryFromWorkouts()
        composeRule.onNodeWithTag("library_search").performTextInput("zzzz")

        waitForTag("library_clear")
        composeRule.onNodeWithTag("library_clear").performClick()
        waitForCount(exercises.size)
    }

    @Test
    fun homeShortcutOpensTheLibraryInsideTheWorkoutsTab() {
        composeRule.onNodeWithTag("home_library").performClick()

        waitForTag("screen_library")
        composeRule.onNodeWithTag("nav_workouts").assertIsSelected()
    }
}
