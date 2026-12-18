package com.fitbuddy.domain.repository

import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WorkoutPlan
import java.time.DayOfWeek
import kotlinx.coroutines.flow.Flow

/** Every change is saved immediately, so nothing is lost if the app is closed mid-edit. */
interface WorkoutPlanRepository {
    /** All plans, most recently created first, with days and exercises in order. */
    fun observePlans(): Flow<List<WorkoutPlan>>

    /** Creates the plan with the split's default days and returns its id. */
    suspend fun createPlan(name: String, splitType: SplitType, locationId: Long?): Long
    /**
     * Saves a complete plan in one transaction and returns its id. When [schedule] is
     * given (weekday to index in [PlanDraft.days]), it replaces the whole weekly schedule.
     */
    suspend fun savePlan(draft: PlanDraft, schedule: Map<DayOfWeek, Int>? = null): Long

    suspend fun updatePlan(id: Long, name: String, splitType: SplitType, locationId: Long?)
    suspend fun deletePlan(id: Long)

    /** Copies the plan with its days and exercises; schedule entries are not copied. Returns the new id. */
    suspend fun duplicatePlan(id: Long, newName: String): Long

    suspend fun addDay(planId: Long, name: String): Long
    suspend fun renameDay(dayId: Long, name: String)
    suspend fun deleteDay(dayId: Long)
    suspend fun duplicateDay(dayId: Long, newName: String): Long
    suspend fun reorderDays(planId: Long, orderedDayIds: List<Long>)

    suspend fun addExercise(dayId: Long, exerciseId: String, targets: ExerciseTargets): Long
    suspend fun updateTargets(plannedExerciseId: Long, targets: ExerciseTargets)
    suspend fun removeExercise(plannedExerciseId: Long)
    suspend fun reorderExercises(dayId: Long, orderedIds: List<Long>)

    /** Workout day id per weekday; weekdays without an entry are rest days. */
    fun observeSchedule(): Flow<Map<DayOfWeek, Long>>
    suspend fun setScheduledDay(dayOfWeek: DayOfWeek, workoutDayId: Long?)
}
