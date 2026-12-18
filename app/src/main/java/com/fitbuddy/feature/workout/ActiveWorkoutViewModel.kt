package com.fitbuddy.feature.workout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.LastPerformance
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SessionExercise
import com.fitbuddy.domain.model.SessionState
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.WeightConversion
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.model.WorkoutSession
import com.fitbuddy.domain.model.WorkoutSet
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.LocationRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.WorkoutSessionRepository
import com.fitbuddy.domain.session.SessionMath
import com.fitbuddy.feature.planner.formatWeightNumber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Schedules the "rest is over" reminder; implemented with an inexact alarm in the app layer. */
interface RestAlarm {
    fun schedule(atMillis: Long)
    fun cancel()
}

data class ActiveWorkoutUiState(
    val isLoading: Boolean = true,
    val session: WorkoutSession? = null,
    val exerciseIndex: Int = 0,
    val selectedSet: WorkoutSet? = null,
    val catalog: Map<String, Exercise> = emptyMap(),
    val location: WorkoutLocation? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val lastPerformance: LastPerformance? = null,
) {
    val exercise: SessionExercise? get() = session?.exercises?.getOrNull(exerciseIndex)
    val isPaused: Boolean get() = session?.state == SessionState.PAUSED
    val isEditingCompletedSet: Boolean get() = selectedSet?.status == SetStatus.COMPLETED

    /** Catalogue alternatives that the session's location can support. */
    val alternatives: List<Exercise>
        get() {
            val current = exercise?.let { catalog[it.exerciseId] } ?: return emptyList()
            return current.alternativeIds.mapNotNull(catalog::get).filter { location == null || it.canBeDoneAt(location) }
        }
}

private data class Selection(val exerciseId: Long? = null, val setId: Long? = null)

class ActiveWorkoutViewModel(
    private val sessionId: Long,
    private val sessionRepository: WorkoutSessionRepository,
    exerciseRepository: ExerciseRepository,
    locationRepository: LocationRepository,
    preferencesRepository: UserPreferencesRepository,
    private val restAlarm: RestAlarm,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /** Null fields mean "follow the workout": the first exercise and set still to do. */
    private val selection = MutableStateFlow(Selection())
    private val lastPerformances = MutableStateFlow<Map<String, LastPerformance?>>(emptyMap())

    // The set entry is edited locally so typing never waits for the database.
    var amount by mutableStateOf("")
        private set
    var weight by mutableStateOf("")
        private set
    var rpe by mutableStateOf<Int?>(null)
        private set
    private var entryKey: Pair<Long, Boolean>? = null
    private var entryTouched = false

    private val session = sessionRepository.observeSession(sessionId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val location = session.map { it?.locationId }.distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else locationRepository.observeLocation(id) }

    private val context = combine(
        exerciseRepository.observeExercises(),
        location,
        preferencesRepository.preferences,
    ) { exercises, location, preferences -> Triple(exercises.associateBy { it.id }, location, preferences.weightUnit) }

    val uiState: StateFlow<ActiveWorkoutUiState> = combine(session, context, selection, lastPerformances) { session, context, selection, last ->
        val (catalog, location, unit) = context
        if (session == null) return@combine ActiveWorkoutUiState(isLoading = false, catalog = catalog, weightUnit = unit)
        val index = selection.exerciseId?.let { id -> session.exercises.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
            ?: SessionMath.currentExerciseIndex(session)
        val exercise = session.exercises.getOrNull(index)
        val set = selection.setId?.let { id -> exercise?.sets?.find { it.id == id } }
            ?: exercise?.sets?.firstOrNull { it.status == SetStatus.PLANNED }
        val lastTime = exercise?.let { last[it.exerciseId] }
        if (exercise != null && exercise.exerciseId !in last) loadLastPerformance(exercise.exerciseId)
        if (exercise != null && set != null) prepareEntry(exercise, set, lastTime, unit)
        ActiveWorkoutUiState(
            isLoading = false,
            session = session,
            exerciseIndex = index,
            selectedSet = set,
            catalog = catalog,
            location = location,
            weightUnit = unit,
            lastPerformance = lastTime,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActiveWorkoutUiState())

    init {
        // The reminder follows the stored deadline, so it survives this screen closing.
        viewModelScope.launch {
            session.map { if (it?.state == SessionState.IN_PROGRESS) it.restEndsAt else null }
                .distinctUntilChanged()
                .collect { endsAt -> if (endsAt != null && endsAt > clock()) restAlarm.schedule(endsAt) else restAlarm.cancel() }
        }
    }

    private fun loadLastPerformance(exerciseId: String) {
        lastPerformances.update { if (exerciseId in it) it else it + (exerciseId to null) }
        viewModelScope.launch {
            val last = sessionRepository.lastPerformance(exerciseId, sessionId)
            lastPerformances.update { it + (exerciseId to last) }
        }
    }

    /** Fills the entry when the selected set changes, and once more when last time's numbers arrive if untouched. */
    private fun prepareEntry(exercise: SessionExercise, set: WorkoutSet, lastTime: LastPerformance?, unit: WeightUnit) {
        val key = set.id to (lastTime != null)
        if (key == entryKey || (key.first == entryKey?.first && entryTouched)) return
        if (key.first != entryKey?.first) entryTouched = false
        entryKey = key
        val entry = SessionMath.defaultEntry(exercise, set, lastTime)
        amount = entry.amount.toString()
        weight = entry.weightKg?.let { formatWeightNumber(WeightConversion.fromKg(it, unit)) }.orEmpty()
        rpe = set.rpe
    }

    fun onAmountChange(value: String) {
        entryTouched = true
        amount = value.filter(Char::isDigit).take(3)
    }

    fun onWeightChange(value: String) {
        entryTouched = true
        weight = value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
    }

    fun adjustAmount(direction: Int) {
        val measure = uiState.value.exercise?.targets?.measure ?: Measure.REPS
        val step = if (measure == Measure.SECONDS) SECONDS_STEP else 1
        val range = WorkoutRules.amountRange(measure)
        onAmountChange(((amount.toIntOrNull() ?: 0) + direction * step).coerceIn(range).toString())
    }

    fun adjustWeight(direction: Int) {
        val unit = uiState.value.weightUnit
        val step = if (unit == WeightUnit.KG) KG_STEP else LB_STEP
        val current = weight.replace(',', '.').toDoubleOrNull() ?: 0.0
        val next = (current + direction * step).coerceAtLeast(0.0)
        onWeightChange(if (next == 0.0 && direction < 0) "" else formatWeightNumber(next))
    }

    fun selectRpe(value: Int?) {
        entryTouched = true
        rpe = value
    }

    /** Null when the entry cannot be saved; the screen disables the button in that case. */
    fun entryWeightKg(): Result<Double?> {
        if (weight.isBlank()) return Result.success(null)
        val value = weight.replace(',', '.').toDoubleOrNull() ?: return Result.failure(IllegalArgumentException())
        val kg = WeightConversion.toKg(value, uiState.value.weightUnit)
        return if (kg in WorkoutRules.WEIGHT_KG) Result.success(kg) else Result.failure(IllegalArgumentException())
    }

    fun entryIsValid(): Boolean {
        val measure = uiState.value.exercise?.targets?.measure ?: return false
        val value = amount.toIntOrNull() ?: return false
        return value in WorkoutRules.amountRange(measure) && entryWeightKg().isSuccess
    }

    fun completeSet() {
        val state = uiState.value
        val exercise = state.exercise ?: return
        val set = state.selectedSet ?: return
        if (!entryIsValid()) return
        val value = amount.toInt()
        val kg = entryWeightKg().getOrNull()
        val finishesExercise = set.status == SetStatus.PLANNED && exercise.sets.count { it.status == SetStatus.PLANNED } == 1
        action {
            sessionRepository.completeSet(set.id, value, kg, rpe)
            selection.update { current ->
                Selection(exerciseId = if (finishesExercise) null else current.exerciseId, setId = null)
            }
        }
    }

    fun reopenSelectedSet() {
        val set = uiState.value.selectedSet?.takeIf { it.status == SetStatus.COMPLETED } ?: return
        action { sessionRepository.reopenSet(set.id) }
    }

    fun selectSet(setId: Long) = selection.update { it.copy(exerciseId = uiState.value.exercise?.id, setId = setId) }

    fun showExercise(index: Int) {
        val exercise = uiState.value.session?.exercises?.getOrNull(index) ?: return
        selection.value = Selection(exerciseId = exercise.id)
    }

    fun addSet() {
        val exercise = uiState.value.exercise ?: return
        action {
            val id = sessionRepository.addSet(exercise.id)
            selection.value = Selection(exerciseId = exercise.id, setId = id)
        }
    }

    fun removeSet(setId: Long) = action {
        sessionRepository.removeSet(setId)
        selection.update { if (it.setId == setId) it.copy(setId = null) else it }
    }

    fun toggleSkip() {
        val exercise = uiState.value.exercise ?: return
        action {
            sessionRepository.setSkipped(exercise.id, !exercise.skipped)
            // After skipping, move on to whatever is next.
            if (!exercise.skipped) selection.value = Selection()
        }
    }

    fun replaceWith(exerciseId: String) {
        val exercise = uiState.value.exercise ?: return
        action { sessionRepository.replaceExercise(exercise.id, exerciseId) }
    }

    fun pause() = action { sessionRepository.pause(sessionId) }

    fun resume() = action { sessionRepository.resume(sessionId) }

    fun skipRest() = action { sessionRepository.skipRest(sessionId) }

    fun extendRest() = action { sessionRepository.extendRest(sessionId, REST_EXTENSION_SECONDS) }

    fun saveNotes(notes: String) = action { sessionRepository.setNotes(sessionId, notes) }

    fun finish(onFinished: () -> Unit) = action {
        sessionRepository.finish(sessionId)
        onFinished()
    }

    fun cancel(onCancelled: () -> Unit) = action {
        sessionRepository.cancel(sessionId)
        onCancelled()
    }

    /**
     * The screen only offers actions the current state allows, but taps can race a
     * state change (for example double-tapping Finish). A rejected action is ignored
     * rather than crashing mid-workout; nothing was written in that case.
     */
    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (rejected: IllegalArgumentException) {
                // Ignored, see above.
            } catch (rejected: IllegalStateException) {
                // Cancellation is an IllegalStateException too and must propagate.
                if (rejected is CancellationException) throw rejected
            }
        }
    }

    companion object {
        const val SECONDS_STEP = 5
        const val KG_STEP = 2.5
        const val LB_STEP = 5.0
        const val REST_EXTENSION_SECONDS = 30

        fun factory(
            sessionId: Long,
            sessionRepository: WorkoutSessionRepository,
            exerciseRepository: ExerciseRepository,
            locationRepository: LocationRepository,
            preferencesRepository: UserPreferencesRepository,
            restAlarm: RestAlarm,
        ) = viewModelFactory {
            initializer {
                ActiveWorkoutViewModel(sessionId, sessionRepository, exerciseRepository, locationRepository, preferencesRepository, restAlarm)
            }
        }
    }
}
