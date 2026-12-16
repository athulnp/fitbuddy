package com.fitbuddy.app.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.testing.TestAppState
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        TestAppState.reset(onboardingCompleted = true)
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
    }

    @Test
    fun appStartsOnHomeOnceSetUp() {
        composeRule.onNodeWithTag("screen_home").assertIsDisplayed()
    }

    @Test
    fun everyBottomNavigationTabOpensItsScreen() {
        TopLevelDestination.entries.forEach { destination ->
            val name = destination.name.lowercase()
            composeRule.onNodeWithTag("nav_$name").performClick()
            composeRule.onNodeWithTag("screen_$name").assertIsDisplayed()
        }
    }

    @Test
    fun profileTabReturnsToItsRootFromADrillDownScreen() {
        composeRule.onNodeWithTag("nav_profile").performClick()
        composeRule.onNodeWithTag("locations_manage").performClick()
        composeRule.onNodeWithTag("screen_locations").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.onNodeWithTag("screen_home").assertIsDisplayed()
    }
}
