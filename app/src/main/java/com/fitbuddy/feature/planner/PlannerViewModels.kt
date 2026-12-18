package com.fitbuddy.feature.planner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.PlannedExercise
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutDay
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.model.WorkoutPlan
import com.fitbuddy.domain.planner.ScheduleValidation
import com.fitbuddy.domain.planner.ScheduleWarning
import com.fitbuddy.domain.planner.WorkoutDuration
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.LocationRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.UserProfileRepository
import com.fitbuddy.domain.repository.WorkoutPlanRepository
import java.time.DayOfWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Summary of one workout day, shared by the plan editor and the schedule. */
data class DaySummary(
    val id: Long,
    val name: String,
    val exerciseCount: Int,
    val minutes: Int,
    val muscles: Set<MuscleGroup>,
)

internal fun WorkoutDay.summarize(catalog: Map<String, Exercise>) = DaySummary(
    id = id,
    name = name,
    exerciseCount = exercises.size,
    minutes = WorkoutDuration.estimateMinutes(exercises.map { it.targets }),
    muscles = exercises.flatMapTo(sortedSetOf()) { catalog[it.exerciseId]?.primaryMuscles.orEmpty() },
)

private fun <T> List<T>.moved(index: Int, delta: Int): List<T>? {
    val target = index + delta
    if (index < 0 || target !in indices) return null
    return toMutableList().apply { add(target, removeAt(index)) }
}

// ---- Plan list (Workouts tab) ----

data class WorkoutsUiState(
    val isLoading: Boolean = true,
    val plans: List<WorkoutPlan> = emptyList(),
    val locations: List<WorkoutLocation> = emptyList(),
)

class WorkoutsViewModel(
    private val planRepository: WorkoutPlanRepository,
    locationRepository: LocationRepository,
) : ViewModel() {

    val uiState: StateFlow<WorkoutsUiState> = combine(
        planRepository.observePlans(),
        locationRepository.observeLocations(),
    ) { plans, locations -> WorkoutsUiState(isLoading = false, plans = plans, locations = locations) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutsUiState())

    fun createPlan(name: String, splitType: SplitType, locationId: Long?, onCreated: (Long) -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch { onCreated(planRepository.createPlan(name.take(WorkoutRules.MAX_PLAN_NAME), splitType, locationId)) }
    }

    companion object {
        fun factory(planRepository: WorkoutPlanRepository, locationRepository: LocationRepository) =
            viewModelFactory { initializer { WorkoutsViewModel(planRepository, locationRepository) } }
    }
}

// ---- Plan editor ----

data class PlanEditorUiState(
    val isLoading: Boolean = true,
    val plan: WorkoutPlan? = null,
    val days: List<DaySummary> = emptyList(),
    val locations: List<WorkoutLocation> = emptyList(),
)

class PlanEditorViewModel(
    private val planId: Long,
    private val planRepository: WorkoutPlanRepository,
    exerciseRepository: ExerciseRepository,
    locationRepository: LocationRepository,
) : ViewModel() {

    /** Edited locally so typing never waits for the database; every change is saved straight away. */
    var name by mutableStateOf<String?>(null)
        private set

    val uiState: StateFlow<PlanEditorUiState> = combine(
        planRepository.observePlans(),
        exerciseRepository.observeExercises(),
        locationRepository.observeLocations(),
    ) { plans, exercises, locations ->
        val plan = plans.find { it.id == planId }
        if (plan != null && name == null) name = plan.name
        val catalog = exercises.associateBy { it.id }
        PlanEditorUiState(
            isLoading = false,
            plan = plan,
            days = plan?.days.orEmpty().map { it.summarize(catalog) },
            locations = locations,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanEditorUiState())

    private val plan get() = uiState.value.plan

    fun onNameChange(value: String) {
        val trimmed = value.take(WorkoutRules.MAX_PLAN_NAME)
        name = trimmed
        val plan = plan ?: return
        if (trimmed.isNotBlank()) save { planRepository.updatePlan(planId, trimmed, plan.splitType, plan.locationId) }
    }

    fun setSplit(splitType: SplitType) {
        val plan = plan ?: return
        save { planRepository.updatePlan(planId, plan.name, splitType, plan.locationId) }
    }

    fun setLocation(locationId: Long?) {
        val plan = plan ?: return
        save { planRepository.updatePlan(planId, plan.name, plan.splitType, locationId) }
    }

    fun addDay(defaultName: (Int) -> String) {
        val count = plan?.days?.size ?: return
        if (count >= WorkoutRules.MAX_DAYS_PER_PLAN) return
        save { planRepository.addDay(planId, defaultName(count + 1)) }
    }

    fun moveDay(dayId: Long, delta: Int) {
        val ids = plan?.days?.map { it.id } ?: return
        val reordered = ids.moved(ids.indexOf(dayId), delta) ?: return
        save { planRepository.reorderDays(planId, reordered) }
    }

    fun duplicate(copyName: (String) -> String, onDuplicated: (Long) -> Unit) {
        val plan = plan ?: return
        viewModelScope.launch {
            onDuplicated(planRepository.duplicatePlan(planId, copyName(plan.name).take(WorkoutRules.MAX_PLAN_NAME)))
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            planRepository.deletePlan(planId)
            onDeleted()
        }
    }

    private fun save(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        fun factory(
            planId: Long,
            planRepository: WorkoutPlanRepository,
            exerciseRepository: ExerciseRepository,
            locationRepository: LocationRepository,
        ) = viewModelFactory { initializer { PlanEditorViewModel(planId, planRepository, exerciseRepository, locationRepository) } }
    }
}

// ---- Workout day editor ----

data class PlannedRow(val planned: PlannedExercise, val exercise: Exercise?)

data class WorkoutDayUiState(
    val isLoading: Boolean = true,
    val day: WorkoutDay? = null,
    val rows: List<PlannedRow> = emptyList(),
    val minutes: Int = 0,
    val muscles: Set<MuscleGroup> = emptySet(),
    val location: WorkoutLocation? = null,
    /** Exercises in this day that the plan's location cannot support. */
    val unavailable: List<String> = emptyList(),
    val weightUnit: WeightUnit = WeightUnit.KG,
) {
    val canAddExercise: Boolean get() = rows.size < WorkoutRules.MAX_EXERCISES_PER_DAY
}

class WorkoutDayViewModel(
    private val dayId: Long,
    private val planRepository: WorkoutPlanRepository,
    exerciseRepository: ExerciseRepository,
    locationRepository: LocationRepository,
    preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    var name by mutableStateOf<String?>(null)
        private set

    val uiState: StateFlow<WorkoutDayUiState> = combine(
        planRepository.observePlans(),
        exerciseRepository.observeExercises(),
        locationRepository.observeLocations(),
        preferencesRepository.preferences,
    ) { plans, exercises, locations, preferences ->
        val plan = plans.find { plan -> plan.days.any { it.id == dayId } }
        val day = plan?.days?.find { it.id == dayId }
        if (day != null && name == null) name = day.name
        val catalog = exercises.associateBy { it.id }
        val location = locations.find { it.id == plan?.locationId }
        val rows = day?.exercises.orEmpty().map { PlannedRow(it, catalog[it.exerciseId]) }
        val summary = day?.summarize(catalog)
        WorkoutDayUiState(
            isLoading = false,
            day = day,
            rows = rows,
            minutes = summary?.minutes ?: 0,
            muscles = summary?.muscles.orEmpty(),
            location = location,
            unavailable = if (location == null) emptyList() else {
                rows.mapNotNull { it.exercise }.filterNot { it.canBeDoneAt(location) }.map { it.name }.distinct()
            },
            weightUnit = preferences.weightUnit,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutDayUiState())

    private val day get() = uiState.value.day

    fun onNameChange(value: String) {
        val trimmed = value.take(WorkoutRules.MAX_DAY_NAME)
        name = trimmed
        if (trimmed.isNotBlank()) viewModelScope.launch { planRepository.renameDay(dayId, trimmed) }
    }

    fun move(plannedId: Long, delta: Int) {
        val ids = day?.exercises?.map { it.id } ?: return
        val reordered = ids.moved(ids.indexOf(plannedId), delta) ?: return
        viewModelScope.launch { planRepository.reorderExercises(dayId, reordered) }
    }

    fun remove(plannedId: Long) {
        viewModelScope.launch { planRepository.removeExercise(plannedId) }
    }

    /** Returns false (and saves nothing) when the targets break [WorkoutRules]. */
    fun updateTargets(plannedId: Long, targets: ExerciseTargets): Boolean {
        if (WorkoutRules.validate(targets).isNotEmpty()) return false
        viewModelScope.launch { planRepository.updateTargets(plannedId, targets) }
        return true
    }

    fun duplicate(copyName: (String) -> String, onDuplicated: (Long) -> Unit) {
        val day = day ?: return
        viewModelScope.launch {
            onDuplicated(planRepository.duplicateDay(dayId, copyName(day.name).take(WorkoutRules.MAX_DAY_NAME)))
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            planRepository.deleteDay(dayId)
            onDeleted()
        }
    }

    companion object {
        fun factory(
            dayId: Long,
            planRepository: WorkoutPlanRepository,
            exerciseRepository: ExerciseRepository,
            locationRepository: LocationRepository,
            preferencesRepository: UserPreferencesRepository,
        ) = viewModelFactory {
            initializer { WorkoutDayViewModel(dayId, planRepository, exerciseRepository, locationRepository, preferencesRepository) }
        }
    }
}

// ---- Exercise picker ----

class ExercisePickerViewModel(
    private val dayId: Long,
    private val planRepository: WorkoutPlanRepository,
    private val exerciseRepository: ExerciseRepository,
) : ViewModel() {
    private var adding = false

    /** Adds once even if the user double-taps, then reports back so the screen can close. */
    fun add(exerciseId: String, onAdded: () -> Unit) {
        if (adding) return
        adding = true
        viewModelScope.launch {
            val measure = exerciseRepository.observeExercises().first().find { it.id == exerciseId }?.measure ?: Measure.REPS
            planRepository.addExercise(dayId, exerciseId, WorkoutRules.defaultTargetsFor(measure))
            onAdded()
        }
    }

    companion object {
        fun factory(dayId: Long, planRepository: WorkoutPlanRepository, exerciseRepository: ExerciseRepository) =
            viewModelFactory { initializer { ExercisePickerViewModel(dayId, planRepository, exerciseRepository) } }
    }
}

// ---- Weekly schedule (Plans tab) ----

data class ScheduleOption(val dayId: Long, val planName: String, val dayName: String)

data class ScheduleUiState(
    val isLoading: Boolean = true,
    val assignments: Map<DayOfWeek, ScheduleOption> = emptyMap(),
    val options: List<ScheduleOption> = emptyList(),
    val warnings: List<ScheduleWarning> = emptyList(),
)

class ScheduleViewModel(
    private val planRepository: WorkoutPlanRepository,
    exerciseRepository: ExerciseRepository,
    profileRepository: UserProfileRepository,
) : ViewModel() {

    val uiState: StateFlow<ScheduleUiState> = combine(
        planRepository.observePlans(),
        planRepository.observeSchedule(),
        exerciseRepository.observeExercises(),
        profileRepository.observeProfile(),
    ) { plans, schedule, exercises, profile ->
        val catalog = exercises.associateBy { it.id }
        val options = plans.flatMap { plan -> plan.days.map { ScheduleOption(it.id, plan.name, it.name) } }
        val optionsById = options.associateBy { it.dayId }
        val daysById = plans.flatMap { it.days }.associateBy { it.id }
        ScheduleUiState(
            isLoading = false,
            assignments = schedule.mapNotNull { (weekday, dayId) -> optionsById[dayId]?.let { weekday to it } }.toMap(),
            options = options,
            warnings = ScheduleValidation.validate(
                musclesByDay = schedule.mapNotNull { (weekday, dayId) ->
                    daysById[dayId]?.let { weekday to it.summarize(catalog).muscles }
                }.toMap(),
                availableDays = profile?.daysPerWeek,
            ),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScheduleUiState())

    fun assign(dayOfWeek: DayOfWeek, workoutDayId: Long?) {
        viewModelScope.launch { planRepository.setScheduledDay(dayOfWeek, workoutDayId) }
    }

    companion object {
        fun factory(
            planRepository: WorkoutPlanRepository,
            exerciseRepository: ExerciseRepository,
            profileRepository: UserProfileRepository,
        ) = viewModelFactory { initializer { ScheduleViewModel(planRepository, exerciseRepository, profileRepository) } }
    }
}
