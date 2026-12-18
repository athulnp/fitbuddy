package com.fitbuddy.testing

import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.PlannedExercise
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WorkoutDay
import com.fitbuddy.domain.model.WorkoutPlan
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.domain.repository.WorkoutPlanRepository
import java.time.DayOfWeek
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.LocationRepository
import com.fitbuddy.domain.repository.SetupRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.UserProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakePreferencesRepository : UserPreferencesRepository {
    private val state = MutableStateFlow(UserPreferences())
    override val preferences: StateFlow<UserPreferences> = state
    override suspend fun setWeightUnit(unit: WeightUnit) = state.update { it.copy(weightUnit = unit) }
    override suspend fun setOnboardingCompleted(completed: Boolean) =
        state.update { it.copy(onboardingCompleted = completed) }
}

class FakeProfileRepository(initial: UserProfile? = null) : UserProfileRepository {
    val profile = MutableStateFlow(initial)
    var failSave = false
    override fun observeProfile(): Flow<UserProfile?> = profile
    override suspend fun saveProfile(profile: UserProfile) {
        check(!failSave) { "save failed" }
        this.profile.value = profile
    }
}

class FakeLocationRepository : LocationRepository {
    val locations = MutableStateFlow<List<WorkoutLocation>>(emptyList())
    private var nextId = 1L

    override fun observeEquipmentCatalog(): Flow<List<Equipment>> = flowOf(EquipmentCatalog.all)
    override fun observeLocations(): Flow<List<WorkoutLocation>> = locations
    override fun observeLocation(id: Long): Flow<WorkoutLocation?> = locations.map { list -> list.find { it.id == id } }

    override suspend fun addLocation(location: NewLocation): Long {
        val id = nextId++
        locations.update { it + WorkoutLocation(id, location.type, location.name, location.equipmentIds) }
        return id
    }

    override suspend fun renameLocation(id: Long, name: String) =
        locations.update { list -> list.map { if (it.id == id) it.copy(name = name) else it } }

    override suspend fun setEquipmentAvailable(id: Long, equipmentId: String, available: Boolean) =
        locations.update { list ->
            list.map {
                if (it.id != id) it
                else it.copy(equipmentIds = if (available) it.equipmentIds + equipmentId else it.equipmentIds - equipmentId)
            }
        }

    override suspend fun deleteLocation(id: Long) = locations.update { list -> list.filterNot { it.id == id } }
}

class FakeSetupRepository : SetupRepository {
    var savedProfile: UserProfile? = null
    var savedLocations: List<NewLocation>? = null
    var failSave = false

    override suspend fun completeSetup(profile: UserProfile, locations: List<NewLocation>) {
        check(!failSave) { "save failed" }
        savedProfile = profile
        savedLocations = locations
    }
}

class FakeExerciseRepository(initial: List<Exercise> = emptyList()) : ExerciseRepository {
    val exercises = MutableStateFlow(initial)
    override fun observeExercises(): Flow<List<Exercise>> = exercises
}

class FakeWorkoutPlanRepository : WorkoutPlanRepository {
    val plans = MutableStateFlow<List<WorkoutPlan>>(emptyList())
    val schedule = MutableStateFlow<Map<DayOfWeek, Long>>(emptyMap())
    private var nextId = 1L

    override fun observePlans(): Flow<List<WorkoutPlan>> = plans

    override suspend fun createPlan(name: String, splitType: SplitType, locationId: Long?): Long {
        val id = nextId++
        val days = WorkoutRules.defaultDayNames(splitType).map { WorkoutDay(nextId++, id, it, emptyList()) }
        plans.update { listOf(WorkoutPlan(id, name, splitType, locationId, days)) + it }
        return id
    }

    override suspend fun savePlan(draft: PlanDraft, schedule: Map<DayOfWeek, Int>?): Long {
        val id = nextId++
        val days = draft.days.map { day ->
            WorkoutDay(nextId++, id, day.name, day.exercises.map { PlannedExercise(nextId++, it.exerciseId, it.targets) })
        }
        plans.update { listOf(WorkoutPlan(id, draft.name, draft.splitType, draft.locationId, days)) + it }
        if (schedule != null) this.schedule.value = schedule.mapValues { (_, index) -> days[index].id }
        return id
    }

    override suspend fun updatePlan(id: Long, name: String, splitType: SplitType, locationId: Long?) =
        updatePlanWhere({ it.id == id }) { it.copy(name = name, splitType = splitType, locationId = locationId) }

    override suspend fun deletePlan(id: Long) = plans.update { list -> list.filterNot { it.id == id } }

    override suspend fun duplicatePlan(id: Long, newName: String): Long {
        val source = plans.value.first { it.id == id }
        val newId = nextId++
        val days = source.days.map { day -> day.copy(id = nextId++, planId = newId, exercises = day.exercises.map { it.copy(id = nextId++) }) }
        plans.update { listOf(source.copy(id = newId, name = newName, days = days)) + it }
        return newId
    }

    override suspend fun addDay(planId: Long, name: String): Long {
        val id = nextId++
        updatePlanWhere({ it.id == planId }) { it.copy(days = it.days + WorkoutDay(id, planId, name, emptyList())) }
        return id
    }

    override suspend fun renameDay(dayId: Long, name: String) = updateDay(dayId) { it.copy(name = name) }

    override suspend fun deleteDay(dayId: Long) =
        updatePlanWhere({ plan -> plan.days.any { it.id == dayId } }) { plan -> plan.copy(days = plan.days.filterNot { it.id == dayId }) }

    override suspend fun duplicateDay(dayId: Long, newName: String): Long {
        val id = nextId++
        updatePlanWhere({ plan -> plan.days.any { it.id == dayId } }) { plan ->
            val source = plan.days.first { it.id == dayId }
            plan.copy(days = plan.days + source.copy(id = id, name = newName, exercises = source.exercises.map { it.copy(id = nextId++) }))
        }
        return id
    }

    override suspend fun reorderDays(planId: Long, orderedDayIds: List<Long>) =
        updatePlanWhere({ it.id == planId }) { plan -> plan.copy(days = orderedDayIds.map { id -> plan.days.first { it.id == id } }) }

    override suspend fun addExercise(dayId: Long, exerciseId: String, targets: ExerciseTargets): Long {
        val id = nextId++
        updateDay(dayId) { it.copy(exercises = it.exercises + PlannedExercise(id, exerciseId, targets)) }
        return id
    }

    override suspend fun updateTargets(plannedExerciseId: Long, targets: ExerciseTargets) =
        updateExercises { list -> list.map { if (it.id == plannedExerciseId) it.copy(targets = targets) else it } }

    override suspend fun removeExercise(plannedExerciseId: Long) =
        updateExercises { list -> list.filterNot { it.id == plannedExerciseId } }

    override suspend fun reorderExercises(dayId: Long, orderedIds: List<Long>) =
        updateDay(dayId) { day -> day.copy(exercises = orderedIds.map { id -> day.exercises.first { it.id == id } }) }

    override fun observeSchedule(): Flow<Map<DayOfWeek, Long>> = schedule

    override suspend fun setScheduledDay(dayOfWeek: DayOfWeek, workoutDayId: Long?) =
        schedule.update { if (workoutDayId == null) it - dayOfWeek else it + (dayOfWeek to workoutDayId) }

    private fun updatePlanWhere(predicate: (WorkoutPlan) -> Boolean, change: (WorkoutPlan) -> WorkoutPlan) =
        plans.update { list -> list.map { if (predicate(it)) change(it) else it } }

    private fun updateDay(dayId: Long, change: (WorkoutDay) -> WorkoutDay) =
        plans.update { list -> list.map { plan -> plan.copy(days = plan.days.map { if (it.id == dayId) change(it) else it }) } }

    private fun updateExercises(change: (List<PlannedExercise>) -> List<PlannedExercise>) =
        plans.update { list -> list.map { plan -> plan.copy(days = plan.days.map { it.copy(exercises = change(it.exercises)) }) } }
}
