package com.fitbuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.fitbuddy.core.database.entity.WorkoutDayEntity
import com.fitbuddy.core.database.entity.WorkoutExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutPlanEntity
import com.fitbuddy.core.database.entity.WorkoutScheduleEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class WorkoutPlanDao {

    @Query("SELECT * FROM workout_plan ORDER BY created_at DESC, id DESC")
    abstract fun observePlans(): Flow<List<WorkoutPlanEntity>>

    @Query("SELECT * FROM workout_day ORDER BY position, id")
    abstract fun observeDays(): Flow<List<WorkoutDayEntity>>

    @Query("SELECT * FROM workout_exercise ORDER BY position, id")
    abstract fun observeExercises(): Flow<List<WorkoutExerciseEntity>>

    @Query("SELECT * FROM workout_schedule")
    abstract fun observeSchedule(): Flow<List<WorkoutScheduleEntity>>

    @Query("SELECT * FROM workout_plan WHERE id = :id")
    abstract suspend fun plan(id: Long): WorkoutPlanEntity?

    @Query("SELECT * FROM workout_day WHERE id = :id")
    abstract suspend fun day(id: Long): WorkoutDayEntity?

    @Query("SELECT * FROM workout_day WHERE plan_id = :planId ORDER BY position, id")
    abstract suspend fun daysOf(planId: Long): List<WorkoutDayEntity>

    @Query("SELECT * FROM workout_exercise WHERE day_id = :dayId ORDER BY position, id")
    abstract suspend fun exercisesOf(dayId: Long): List<WorkoutExerciseEntity>

    @Insert
    abstract suspend fun insertPlan(plan: WorkoutPlanEntity): Long

    @Insert
    abstract suspend fun insertDay(day: WorkoutDayEntity): Long

    @Insert
    abstract suspend fun insertExercise(exercise: WorkoutExerciseEntity): Long

    @Insert
    abstract suspend fun insertExercises(exercises: List<WorkoutExerciseEntity>)

    @Query("UPDATE workout_plan SET name = :name, split_type = :splitType, location_id = :locationId, updated_at = :now WHERE id = :id")
    abstract suspend fun updatePlan(id: Long, name: String, splitType: String, locationId: Long?, now: Long)

    @Query("UPDATE workout_plan SET updated_at = :now WHERE id = :id")
    abstract suspend fun touchPlan(id: Long, now: Long)

    @Query("DELETE FROM workout_plan WHERE id = :id")
    abstract suspend fun deletePlan(id: Long)

    @Query("UPDATE workout_day SET name = :name WHERE id = :id")
    abstract suspend fun renameDay(id: Long, name: String)

    @Query("UPDATE workout_day SET position = :position WHERE id = :id")
    abstract suspend fun setDayPosition(id: Long, position: Int)

    @Query("DELETE FROM workout_day WHERE id = :id")
    abstract suspend fun deleteDay(id: Long)

    @Query(
        "UPDATE workout_exercise SET sets = :sets, reps_min = :repsMin, reps_max = :repsMax, " +
            "target_weight_kg = :weightKg, rest_seconds = :restSeconds WHERE id = :id",
    )
    abstract suspend fun updateTargets(id: Long, sets: Int, repsMin: Int, repsMax: Int, weightKg: Double?, restSeconds: Int)

    @Query("UPDATE workout_exercise SET position = :position WHERE id = :id")
    abstract suspend fun setExercisePosition(id: Long, position: Int)

    @Query("DELETE FROM workout_exercise WHERE id = :id")
    abstract suspend fun deleteExercise(id: Long)

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM workout_day WHERE plan_id = :planId")
    abstract suspend fun nextDayPosition(planId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM workout_exercise WHERE day_id = :dayId")
    abstract suspend fun nextExercisePosition(dayId: Long): Int

    @Upsert
    abstract suspend fun upsertSchedule(entry: WorkoutScheduleEntity)

    @Query("DELETE FROM workout_schedule WHERE day_of_week = :dayOfWeek")
    abstract suspend fun clearSchedule(dayOfWeek: Int)

    @Query("DELETE FROM workout_schedule")
    abstract suspend fun clearWholeSchedule()

    /** Copies a day and its exercises into [planId] at [position]. */
    @Transaction
    open suspend fun copyDay(source: WorkoutDayEntity, planId: Long, name: String, position: Int): Long {
        val newDayId = insertDay(WorkoutDayEntity(planId = planId, name = name, position = position))
        insertExercises(exercisesOf(source.id).map { it.copy(id = 0, dayId = newDayId) })
        return newDayId
    }
}
