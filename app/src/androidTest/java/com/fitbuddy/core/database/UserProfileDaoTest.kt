package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.core.database.dao.UserProfileDao
import com.fitbuddy.core.database.entity.UserProfileEntity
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
    private lateinit var dao: UserProfileDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FitBuddyDatabase::class.java).build()
        dao = database.userProfileDao()
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun profileIsNullBeforeCreation() = runTest {
        assertNull(dao.observeById(UserProfileEntity.SINGLE_PROFILE_ID).first())
    }

    @Test
    fun upsertInsertsThenUpdatesTheSingleProfile() = runTest {
        dao.upsert(UserProfileEntity(displayName = "Athul", createdAt = 1L, updatedAt = 1L))
        dao.upsert(UserProfileEntity(displayName = "Athul N", createdAt = 1L, updatedAt = 2L))

        val stored = dao.observeById(UserProfileEntity.SINGLE_PROFILE_ID).first()
        assertEquals("Athul N", stored?.displayName)
        assertEquals(1L, stored?.createdAt)
        assertEquals(2L, stored?.updatedAt)
    }
}
