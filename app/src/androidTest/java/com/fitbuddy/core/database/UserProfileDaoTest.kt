package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.data.repository.RoomUserProfileRepository
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserProfileDaoTest {

    private lateinit var database: FitBuddyDatabase
    private lateinit var repository: RoomUserProfileRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FitBuddyDatabase::class.java).build()
        repository = RoomUserProfileRepository(database.userProfileDao(), CatalogSeeder(database))
    }

    @After
    fun tearDown() = database.close()

    private val profile = UserProfile(
        displayName = "Sam",
        experience = ExperienceLevel.INTERMEDIATE,
        goals = setOf(FitnessGoal.BUILD_MUSCLE, FitnessGoal.LOSE_FAT),
        avoidedMovements = setOf(MovementPattern.HINGE),
        createdAtEpochMillis = 1,
        updatedAtEpochMillis = 1,
    )

    @Test
    fun profileIsNullBeforeCreation() = runTest {
        assertNull(repository.observeProfile().first())
    }

    @Test
    fun profileRoundTripsWithGoalsAndEnumSets() = runTest {
        repository.saveProfile(profile)
        assertEquals(profile, repository.observeProfile().first())
    }

    @Test
    fun savingAgainReplacesGoalsInsteadOfAppending() = runTest {
        repository.saveProfile(profile)
        repository.saveProfile(profile.copy(goals = setOf(FitnessGoal.MOBILITY), updatedAtEpochMillis = 2))

        val stored = repository.observeProfile().first()!!
        assertEquals(setOf(FitnessGoal.MOBILITY), stored.goals)
        assertEquals(2L, stored.updatedAtEpochMillis)
    }

    @Test
    fun deletingTheProfileCascadesToItsGoals() = runTest {
        repository.saveProfile(profile)
        database.openHelper.writableDatabase.execSQL("DELETE FROM user_profile")

        assertEquals(emptyList<String>(), database.userProfileDao().observeGoalIds(UserProfileEntity.SINGLE_PROFILE_ID).first())
    }
}
