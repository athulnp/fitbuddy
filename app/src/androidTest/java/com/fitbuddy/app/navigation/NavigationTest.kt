package com.fitbuddy.app.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appStartsOnHome() {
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
    fun returningToHomeAfterVisitingOtherTabs() {
        composeRule.onNodeWithTag("nav_progress").performClick()
        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.onNodeWithTag("screen_home").assertIsDisplayed()
    }
}
