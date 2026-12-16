package com.fitbuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.fitbuddy.core.database.entity.UserFitnessGoalEntity
import com.fitbuddy.core.database.entity.UserProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = :id")
    abstract fun observeById(id: Long): Flow<UserProfileEntity?>

    @Query("SELECT goal_id FROM user_fitness_goal WHERE profile_id = :profileId")
    abstract fun observeGoalIds(profileId: Long): Flow<List<String>>

    @Upsert
    abstract suspend fun upsert(profile: UserProfileEntity)

    @Query("DELETE FROM user_fitness_goal WHERE profile_id = :profileId")
    abstract suspend fun deleteGoals(profileId: Long)

    @Insert
    abstract suspend fun insertGoals(goals: List<UserFitnessGoalEntity>)

    /** Writes the profile and replaces its goals in one transaction. */
    @Transaction
    open suspend fun saveWithGoals(profile: UserProfileEntity, goalIds: Collection<String>) {
        upsert(profile)
        deleteGoals(profile.id)
        insertGoals(goalIds.map { UserFitnessGoalEntity(profile.id, it) })
    }
}
