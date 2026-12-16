package com.fitbuddy.feature.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.testing.TestAppState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        TestAppState.reset(onboardingCompleted = false)
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun next() = composeRule.onNodeWithTag("onboarding_next").performClick()

    @Test
    fun skipForNowFinishesSetupWithABodyweightHomeLocation() {
        composeRule.onNodeWithTag("onboarding_skip_all").performClick()

        waitForTag("screen_home")
        val locations = runBlocking { TestAppState.container.locationRepository.observeLocations().first() }
        assertEquals(LocationType.HOME, locations.single().type)
        assertEquals(emptySet<String>(), locations.single().equipmentIds)
    }

    @Test
    fun answeringEveryStepSavesTheProfileAndGreetsByName() {
        composeRule.onNodeWithTag("onboarding_start").performClick()
        composeRule.onNodeWithTag("field_name").performTextInput("Sam")
        next()
        composeRule.onNodeWithTag("goal_GET_STRONGER").performClick()
        next()
        composeRule.onNodeWithTag("experience_BEGINNER").performClick()
        next()
        composeRule.onNodeWithTag("location_GYM").performClick()
        next()
        composeRule.onNodeWithTag("onboarding_step_equipment").assertIsDisplayed()
        next()
        composeRule.onNodeWithTag("days_3").performClick()
        composeRule.onNodeWithTag("minutes_45").performClick()
        next()
        next() // Finish on the preferences step.

        waitForTag("screen_home")
        composeRule.onNodeWithText("Sam", substring = true).assertIsDisplayed()

        val profile = runBlocking { TestAppState.container.userProfileRepository.observeProfile().first() }!!
        assertEquals(setOf(FitnessGoal.GET_STRONGER), profile.goals)
        assertEquals(3, profile.daysPerWeek)
        assertEquals(45, profile.sessionMinutes)
        val gym = runBlocking { TestAppState.container.locationRepository.observeLocations().first() }.single()
        assertEquals(LocationType.GYM, gym.type)
    }

    @Test
    fun invalidBirthYearKeepsTheUserOnTheProfileStep() {
        composeRule.onNodeWithTag("onboarding_start").performClick()
        composeRule.onNodeWithTag("field_birth_year").performTextInput("2025")
        next()

        composeRule.onNodeWithTag("onboarding_step_profile").assertIsDisplayed()
        composeRule.onNodeWithText("Enter a year between", substring = true).assertIsDisplayed()
    }

    @Test
    fun customLocationCanBeAddedDuringSetup() {
        composeRule.onNodeWithTag("onboarding_start").performClick()
        repeat(3) { composeRule.onNodeWithTag("onboarding_skip").performClick() }
        composeRule.onNodeWithTag("onboarding_step_locations")
            .performScrollToNode(hasTestTag("custom_location_name"))
        composeRule.onNodeWithTag("custom_location_name").performTextInput("Office")
        composeRule.onNodeWithText("Add").performClick()

        composeRule.onNodeWithText("Office").assertIsDisplayed()
    }
}
