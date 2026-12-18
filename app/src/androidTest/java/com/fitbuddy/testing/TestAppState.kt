package com.fitbuddy.testing

import androidx.test.core.app.ApplicationProvider
import com.fitbuddy.FitBuddyApplication
import com.fitbuddy.app.AppContainer
import kotlinx.coroutines.runBlocking

/** Resets the real app's user data between UI tests. Seeded catalogue rows are kept. */
object TestAppState {
    val container: AppContainer
        get() = ApplicationProvider.getApplicationContext<FitBuddyApplication>().container

    fun reset(onboardingCompleted: Boolean) = runBlocking {
        val db = container.database.openHelper.writableDatabase
        // Cascades remove goal and equipment links.
        db.execSQL("DELETE FROM user_profile")
        db.execSQL("DELETE FROM workout_location")
        db.execSQL("DELETE FROM workout_session") // Cascades to session exercises, sets and records.
        db.execSQL("DELETE FROM progress_measurement")
        db.execSQL("DELETE FROM workout_plan") // Cascades to days, exercises and schedule.
        container.userPreferencesRepository.setOnboardingCompleted(onboardingCompleted)
    }
}
