package com.fitbuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.fitbuddy.core.database.entity.MeasurementEntity
import com.fitbuddy.core.database.entity.PersonalRecordEntity
import com.fitbuddy.core.database.entity.UserEquipmentEntity
import com.fitbuddy.core.database.entity.UserFitnessGoalEntity
import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.core.database.entity.WorkoutDayEntity
import com.fitbuddy.core.database.entity.WorkoutExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutLocationEntity
import com.fitbuddy.core.database.entity.WorkoutPlanEntity
import com.fitbuddy.core.database.entity.WorkoutScheduleEntity
import com.fitbuddy.core.database.entity.WorkoutSessionEntity
import com.fitbuddy.core.database.entity.WorkoutSessionExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutSetEntity

data class ExerciseName(val id: String, val name: String)

/** Whole-table reads and writes for backup and restore; callers wrap them in one transaction. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM user_profile WHERE id = :id")
    suspend fun profile(id: Long = UserProfileEntity.SINGLE_PROFILE_ID): UserProfileEntity?

    @Query("SELECT goal_id FROM user_fitness_goal WHERE profile_id = :id")
    suspend fun goalIds(id: Long = UserProfileEntity.SINGLE_PROFILE_ID): List<String>

    @Query("SELECT * FROM workout_location ORDER BY created_at, id")
    suspend fun locations(): List<WorkoutLocationEntity>

    @Query("SELECT * FROM user_equipment ORDER BY location_id, equipment_id")
    suspend fun userEquipment(): List<UserEquipmentEntity>

    @Query("SELECT * FROM workout_plan ORDER BY created_at, id")
    suspend fun plans(): List<WorkoutPlanEntity>

    @Query("SELECT * FROM workout_day ORDER BY position, id")
    suspend fun days(): List<WorkoutDayEntity>

    @Query("SELECT * FROM workout_exercise ORDER BY position, id")
    suspend fun plannedExercises(): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_schedule ORDER BY day_of_week")
    suspend fun schedule(): List<WorkoutScheduleEntity>

    @Query("SELECT * FROM workout_session WHERE state = 'COMPLETED' ORDER BY started_at, id")
    suspend fun completedSessions(): List<WorkoutSessionEntity>

    @Query(
        """SELECT e.* FROM workout_session_exercise e JOIN workout_session s ON s.id = e.session_id
           WHERE s.state = 'COMPLETED' ORDER BY e.position, e.id""",
    )
    suspend fun completedSessionExercises(): List<WorkoutSessionExerciseEntity>

    @Query(
        """SELECT w.* FROM workout_set w
           JOIN workout_session_exercise e ON e.id = w.session_exercise_id
           JOIN workout_session s ON s.id = e.session_id
           WHERE s.state = 'COMPLETED' ORDER BY w.set_number, w.id""",
    )
    suspend fun completedSets(): List<WorkoutSetEntity>

    @Query("SELECT * FROM personal_record ORDER BY achieved_at, id")
    suspend fun records(): List<PersonalRecordEntity>

    @Query("SELECT * FROM progress_measurement ORDER BY measured_at, id")
    suspend fun measurements(): List<MeasurementEntity>

    @Query("SELECT id FROM exercise")
    suspend fun exerciseIds(): List<String>

    @Query("SELECT id, name FROM exercise")
    suspend fun exerciseNames(): List<ExerciseName>

    @Query("SELECT id FROM equipment")
    suspend fun equipmentIds(): List<String>

    @Query("SELECT COUNT(*) FROM workout_session WHERE state IN ('IN_PROGRESS', 'PAUSED')")
    suspend fun activeSessionCount(): Int

    @Insert
    suspend fun insertProfile(profile: UserProfileEntity)

    @Insert
    suspend fun insertGoals(goals: List<UserFitnessGoalEntity>)

    @Insert
    suspend fun insertLocation(location: WorkoutLocationEntity): Long

    @Insert
    suspend fun insertUserEquipment(rows: List<UserEquipmentEntity>)

    @Insert
    suspend fun insertPlan(plan: WorkoutPlanEntity): Long

    @Insert
    suspend fun insertDay(day: WorkoutDayEntity): Long

    @Insert
    suspend fun insertPlannedExercises(rows: List<WorkoutExerciseEntity>)

    @Insert
    suspend fun insertSchedule(rows: List<WorkoutScheduleEntity>)

    @Insert
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Insert
    suspend fun insertSessionExercise(exercise: WorkoutSessionExerciseEntity): Long

    @Insert
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Insert
    suspend fun insertRecords(records: List<PersonalRecordEntity>)

    @Insert
    suspend fun insertMeasurements(rows: List<MeasurementEntity>)

    // Deleting parents cascades: profile -> goals, plans -> days, exercises and schedule,
    // workouts -> exercises, sets and records, locations -> equipment.
    @Query("DELETE FROM user_profile")
    suspend fun deleteProfile()

    @Query("DELETE FROM workout_session")
    suspend fun deleteSessions()

    @Query("DELETE FROM workout_plan")
    suspend fun deletePlans()

    @Query("DELETE FROM workout_location")
    suspend fun deleteLocations()

    @Query("DELETE FROM progress_measurement")
    suspend fun deleteMeasurements()
}
