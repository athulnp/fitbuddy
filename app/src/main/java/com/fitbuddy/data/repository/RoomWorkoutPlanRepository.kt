package com.fitbuddy.data.repository

import androidx.room.withTransaction
import com.fitbuddy.core.database.ExerciseSeeder
import com.fitbuddy.core.database.FitBuddyDatabase
import com.fitbuddy.core.database.entity.WorkoutDayEntity
import com.fitbuddy.core.database.entity.WorkoutExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutPlanEntity
import com.fitbuddy.core.database.entity.WorkoutScheduleEntity
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.PlannedExercise
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WorkoutDay
import com.fitbuddy.domain.model.WorkoutPlan
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.domain.repository.WorkoutPlanRepository
import java.time.DayOfWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class RoomWorkoutPlanRepository(
    private val database: FitBuddyDatabase,
    private val exerciseSeeder: ExerciseSeeder,
    private val clock: () -> Long = System::currentTimeMillis,
) : WorkoutPlanRepository {

    private val dao = database.workoutPlanDao()

    override fun observePlans(): Flow<List<WorkoutPlan>> = combine(
        dao.observePlans(),
        dao.observeDays(),
        dao.observeExercises(),
    ) { plans, days, exercises ->
        val exercisesByDay = exercises.groupBy { it.dayId }
        val daysByPlan = days.groupBy { it.planId }
        plans.map { plan ->
            WorkoutPlan(
                id = plan.id,
                name = plan.name,
                splitType = plan.splitType,
                locationId = plan.locationId,
                days = daysByPlan[plan.id].orEmpty().map { day ->
                    WorkoutDay(
                        id = day.id,
                        planId = day.planId,
                        name = day.name,
                        exercises = exercisesByDay[day.id].orEmpty().map { it.toDomain() },
                    )
                },
            )
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun createPlan(name: String, splitType: SplitType, locationId: Long?): Long =
        database.withTransaction {
            val now = clock()
            val planId = dao.insertPlan(
                WorkoutPlanEntity(name = name.trim(), splitType = splitType, locationId = locationId, createdAt = now, updatedAt = now),
            )
            WorkoutRules.defaultDayNames(splitType).forEachIndexed { index, dayName ->
                dao.insertDay(WorkoutDayEntity(planId = planId, name = dayName, position = index))
            }
            planId
        }

    override suspend fun savePlan(draft: PlanDraft, schedule: Map<DayOfWeek, Int>?): Long {
        require(draft.days.all { day -> day.exercises.all { WorkoutRules.validate(it.targets).isEmpty() } }) { "Invalid targets" }
        require(schedule.orEmpty().values.all { it in draft.days.indices }) { "Schedule points at a missing day" }
        exerciseSeeder.ensureSeeded() // The foreign keys need the catalogue rows.
        return database.withTransaction {
            val now = clock()
            val planId = dao.insertPlan(
                WorkoutPlanEntity(
                    name = draft.name.trim(),
                    splitType = draft.splitType,
                    locationId = draft.locationId,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            val dayIds = draft.days.mapIndexed { dayPosition, day ->
                val dayId = dao.insertDay(WorkoutDayEntity(planId = planId, name = day.name.trim(), position = dayPosition))
                dao.insertExercises(
                    day.exercises.mapIndexed { position, exercise ->
                        WorkoutExerciseEntity(
                            dayId = dayId,
                            exerciseId = exercise.exerciseId,
                            position = position,
                            sets = exercise.targets.sets,
                            repsMin = exercise.targets.repsMin,
                            repsMax = exercise.targets.repsMax,
                            targetWeightKg = exercise.targets.targetWeightKg,
                            restSeconds = exercise.targets.restSeconds,
                            measure = exercise.targets.measure,
                        )
                    },
                )
                dayId
            }
            if (schedule != null) {
                dao.clearWholeSchedule()
                schedule.forEach { (weekday, dayIndex) -> dao.upsertSchedule(WorkoutScheduleEntity(weekday.value, dayIds[dayIndex])) }
            }
            planId
        }
    }

    override suspend fun updatePlan(id: Long, name: String, splitType: SplitType, locationId: Long?) =
        dao.updatePlan(id, name.trim(), splitType.name, locationId, clock())

    override suspend fun deletePlan(id: Long) = dao.deletePlan(id)

    override suspend fun duplicatePlan(id: Long, newName: String): Long = database.withTransaction {
        val source = checkNotNull(dao.plan(id)) { "Plan $id not found" }
        val now = clock()
        val newId = dao.insertPlan(source.copy(id = 0, name = newName.trim(), createdAt = now, updatedAt = now))
        dao.daysOf(id).forEach { day -> dao.copyDay(day, newId, day.name, day.position) }
        newId
    }

    override suspend fun addDay(planId: Long, name: String): Long = database.withTransaction {
        dao.touchPlan(planId, clock())
        dao.insertDay(WorkoutDayEntity(planId = planId, name = name.trim(), position = dao.nextDayPosition(planId)))
    }

    override suspend fun renameDay(dayId: Long, name: String) = dao.renameDay(dayId, name.trim())

    override suspend fun deleteDay(dayId: Long) = dao.deleteDay(dayId)

    override suspend fun duplicateDay(dayId: Long, newName: String): Long = database.withTransaction {
        val source = checkNotNull(dao.day(dayId)) { "Day $dayId not found" }
        dao.copyDay(source, source.planId, newName.trim(), dao.nextDayPosition(source.planId))
    }

    override suspend fun reorderDays(planId: Long, orderedDayIds: List<Long>) = database.withTransaction {
        orderedDayIds.forEachIndexed { index, id -> dao.setDayPosition(id, index) }
    }

    override suspend fun addExercise(dayId: Long, exerciseId: String, targets: ExerciseTargets): Long {
        exerciseSeeder.ensureSeeded() // The foreign key needs the catalogue row.
        return database.withTransaction {
            dao.insertExercise(
                WorkoutExerciseEntity(
                    dayId = dayId,
                    exerciseId = exerciseId,
                    position = dao.nextExercisePosition(dayId),
                    sets = targets.sets,
                    repsMin = targets.repsMin,
                    repsMax = targets.repsMax,
                    targetWeightKg = targets.targetWeightKg,
                    restSeconds = targets.restSeconds,
                    measure = targets.measure,
                ),
            )
        }
    }

    override suspend fun updateTargets(plannedExerciseId: Long, targets: ExerciseTargets) {
        require(WorkoutRules.validate(targets).isEmpty()) { "Invalid targets $targets" }
        dao.updateTargets(plannedExerciseId, targets.sets, targets.repsMin, targets.repsMax, targets.targetWeightKg, targets.restSeconds)
    }

    override suspend fun removeExercise(plannedExerciseId: Long) = dao.deleteExercise(plannedExerciseId)

    override suspend fun reorderExercises(dayId: Long, orderedIds: List<Long>) = database.withTransaction {
        orderedIds.forEachIndexed { index, id -> dao.setExercisePosition(id, index) }
    }

    override fun observeSchedule(): Flow<Map<DayOfWeek, Long>> = dao.observeSchedule()
        .map { rows -> rows.associate { DayOfWeek.of(it.dayOfWeek) to it.workoutDayId } }

    override suspend fun setScheduledDay(dayOfWeek: DayOfWeek, workoutDayId: Long?) {
        if (workoutDayId == null) {
            dao.clearSchedule(dayOfWeek.value)
        } else {
            dao.upsertSchedule(WorkoutScheduleEntity(dayOfWeek.value, workoutDayId))
        }
    }

    private fun WorkoutExerciseEntity.toDomain() = PlannedExercise(
        id = id,
        exerciseId = exerciseId,
        targets = ExerciseTargets(sets, repsMin, repsMax, targetWeightKg, restSeconds, measure),
    )
}
