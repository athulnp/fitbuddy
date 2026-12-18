package com.fitbuddy.feature.generator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.generator.GenerationResult
import com.fitbuddy.domain.generator.GeneratorInput
import com.fitbuddy.domain.generator.WorkoutGenerator
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.LocationRepository
import com.fitbuddy.domain.repository.UserProfileRepository
import com.fitbuddy.domain.repository.WorkoutPlanRepository
import com.fitbuddy.domain.validation.ProfileRules
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the user can adjust before generating. Starts from the profile; changing it never edits the profile. */
data class GeneratorForm(
    val goal: FitnessGoal,
    val experience: ExperienceLevel,
    /** Null means bodyweight only. */
    val locationId: Long?,
    val sessionsPerWeek: Int,
    val sessionMinutes: Int,
    val avoidedMovements: Set<MovementPattern>,
    val focusMuscles: Set<MuscleGroup>,
)

data class GeneratorUiState(
    val isLoading: Boolean = true,
    val form: GeneratorForm? = null,
    val locations: List<WorkoutLocation> = emptyList(),
    val exercises: Map<String, Exercise> = emptyMap(),
    val result: GenerationResult? = null,
    val isGenerating: Boolean = false,
    val excludedIds: Set<String> = emptySet(),
    val variation: Int = 0,
    /** Defaults to on only when no weekly schedule exists, so an existing one is never replaced by surprise. */
    val applySchedule: Boolean = false,
    val hasSchedule: Boolean = false,
    val isSaving: Boolean = false,
)

private data class LocalState(
    val form: GeneratorForm? = null,
    val result: GenerationResult? = null,
    val isGenerating: Boolean = false,
    val excludedIds: Set<String> = emptySet(),
    val variation: Int = 0,
    val applySchedule: Boolean? = null,
    val isSaving: Boolean = false,
)

class GeneratorViewModel(
    private val planRepository: WorkoutPlanRepository,
    private val exerciseRepository: ExerciseRepository,
    private val locationRepository: LocationRepository,
    private val profileRepository: UserProfileRepository,
    private val generator: WorkoutGenerator = WorkoutGenerator(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val local = MutableStateFlow(LocalState())
    private var generateJob: Job? = null

    val uiState: StateFlow<GeneratorUiState> = combine(
        profileRepository.observeProfile(),
        locationRepository.observeLocations(),
        exerciseRepository.observeExercises(),
        planRepository.observeSchedule(),
        local,
    ) { profile, locations, exercises, schedule, state ->
        val form = state.form ?: GeneratorInput.fromProfile(profile, locations.firstOrNull()).toForm().also { initial ->
            local.update { if (it.form == null) it.copy(form = initial) else it }
        }
        GeneratorUiState(
            isLoading = false,
            form = form,
            locations = locations,
            exercises = exercises.associateBy { it.id },
            result = state.result,
            isGenerating = state.isGenerating,
            excludedIds = state.excludedIds,
            variation = state.variation,
            applySchedule = state.applySchedule ?: schedule.isEmpty(),
            hasSchedule = schedule.isNotEmpty(),
            isSaving = state.isSaving,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GeneratorUiState())

    /** Any change to the inputs makes the previous result stale, so it is cleared. */
    fun updateForm(change: (GeneratorForm) -> GeneratorForm) {
        generateJob?.cancel()
        local.update { state ->
            val form = state.form ?: return@update state
            val changed = change(form).let {
                it.copy(
                    sessionsPerWeek = it.sessionsPerWeek.coerceIn(ProfileRules.DAYS_PER_WEEK),
                    sessionMinutes = it.sessionMinutes.coerceIn(ProfileRules.SESSION_MINUTES),
                )
            }
            state.copy(form = changed, result = null, isGenerating = false, variation = 0)
        }
    }

    fun generate() = regenerate { it.copy(variation = 0) }

    fun anotherVariation() = regenerate { it.copy(variation = it.variation + 1) }

    fun exclude(exerciseId: String) = regenerate { it.copy(excludedIds = it.excludedIds + exerciseId) }

    fun clearExcluded() = regenerate { it.copy(excludedIds = emptySet()) }

    fun setApplySchedule(apply: Boolean) = local.update { it.copy(applySchedule = apply) }

    fun save(name: String, onSaved: (Long) -> Unit) {
        val plan = (local.value.result as? GenerationResult.Success)?.plan ?: return
        if (local.value.isSaving) return
        val form = local.value.form ?: return
        val applySchedule = uiState.value.applySchedule
        local.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val id = try {
                val draft = plan.toDraft(name.trim().take(WorkoutRules.MAX_PLAN_NAME), form.locationId)
                planRepository.savePlan(draft, plan.schedule.takeIf { applySchedule })
            } finally {
                local.update { it.copy(isSaving = false) }
            }
            onSaved(id)
        }
    }

    private fun regenerate(change: (LocalState) -> LocalState) {
        generateJob?.cancel()
        local.update { change(it).copy(isGenerating = true) }
        generateJob = viewModelScope.launch {
            val state = local.value
            val form = state.form ?: return@launch
            val location = locationRepository.observeLocations().first().find { it.id == form.locationId }
            val catalogue = exerciseRepository.observeExercises().first()
            val input = GeneratorInput(
                goal = form.goal,
                experience = form.experience,
                location = location,
                sessionsPerWeek = form.sessionsPerWeek,
                sessionMinutes = form.sessionMinutes,
                avoidedMovements = form.avoidedMovements,
                excludedExerciseIds = state.excludedIds,
                focusMuscles = form.focusMuscles,
                // Session history arrives in M6; until then there is no recent training to consider.
                recentTraining = emptyList(),
                variation = state.variation,
            )
            val result = withContext(computeDispatcher) { generator.generate(input, catalogue) }
            local.update { it.copy(result = result, isGenerating = false) }
        }
    }

    private fun GeneratorInput.toForm() = GeneratorForm(
        goal = goal,
        experience = experience,
        locationId = location?.id,
        sessionsPerWeek = sessionsPerWeek.coerceIn(ProfileRules.DAYS_PER_WEEK),
        sessionMinutes = sessionMinutes.coerceIn(ProfileRules.SESSION_MINUTES),
        avoidedMovements = avoidedMovements,
        focusMuscles = focusMuscles,
    )

    companion object {
        fun factory(
            planRepository: WorkoutPlanRepository,
            exerciseRepository: ExerciseRepository,
            locationRepository: LocationRepository,
            profileRepository: UserProfileRepository,
        ) = viewModelFactory {
            initializer { GeneratorViewModel(planRepository, exerciseRepository, locationRepository, profileRepository) }
        }
    }
}
