package com.fitbuddy.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.progress.ExerciseSeries
import com.fitbuddy.domain.progress.ExerciseSession
import com.fitbuddy.domain.progress.Measurement
import com.fitbuddy.domain.progress.MeasurementRules
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.MuscleWeek
import com.fitbuddy.domain.progress.PeriodSummary
import com.fitbuddy.domain.progress.PersonalRecord
import com.fitbuddy.domain.progress.ProgressMath
import com.fitbuddy.domain.progress.SessionStats
import com.fitbuddy.domain.progress.WeekCount
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.HistoryRepository
import com.fitbuddy.domain.repository.MeasurementRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Today's date and time zone, injectable so date logic can be tested. */
class Clock(val now: () -> Long = System::currentTimeMillis, val zone: () -> ZoneId = ZoneId::systemDefault) {
    fun today(): LocalDate = ProgressMath.date(now(), zone())
}

// ---------------------------------------------------------------- Progress tab

data class ProgressUiState(
    val isLoading: Boolean = true,
    val thisWeek: PeriodSummary = PeriodSummary.EMPTY,
    val lastWeek: PeriodSummary = PeriodSummary.EMPTY,
    val muscles: MuscleWeek = MuscleWeek(),
    val weeks: List<WeekCount> = emptyList(),
    val month: YearMonth = YearMonth.now(),
    val monthSummary: PeriodSummary = PeriodSummary.EMPTY,
    val workoutDays: Set<LocalDate> = emptySet(),
    val today: LocalDate = LocalDate.now(),
    val selectedDay: LocalDate? = null,
    val selectedDaySessions: List<SessionStats> = emptyList(),
    val recentSessions: List<SessionStats> = emptyList(),
    val records: List<PersonalRecord> = emptyList(),
    val bodyWeight: List<Measurement> = emptyList(),
    val weightUnit: WeightUnit = WeightUnit.KG,
    val hasHistory: Boolean = false,
)

private data class CalendarSelection(val month: YearMonth, val day: LocalDate?)

class ProgressViewModel(
    history: HistoryRepository,
    measurements: MeasurementRepository,
    exercises: ExerciseRepository,
    preferences: UserPreferencesRepository,
    private val clock: Clock = Clock(),
) : ViewModel() {

    private val selection = MutableStateFlow(CalendarSelection(YearMonth.from(clock.today()), null))

    /** From the week the screen opened in; a week that starts later is part of it. */
    private val training = combine(
        history.observeTrainedExercises(ProgressMath.weekStart(clock.today()).atStartOfDay(clock.zone()).toInstant().toEpochMilli()),
        exercises.observeExercises(),
        ::Pair,
    )

    val uiState: StateFlow<ProgressUiState> = combine(
        history.observeCompletedSessions(),
        history.observeRecords(),
        measurements.observe(MeasurementType.BODY_WEIGHT),
        preferences.preferences,
        selection,
    ) { sessions, records, weights, prefs, sel ->
        val zone = clock.zone()
        val today = clock.today()
        ProgressUiState(
            isLoading = false,
            thisWeek = ProgressMath.week(sessions, today, zone),
            lastWeek = ProgressMath.week(sessions, today, zone, weeksAgo = 1),
            weeks = ProgressMath.weeklyCounts(sessions, today, zone),
            month = sel.month,
            monthSummary = ProgressMath.month(sessions, sel.month, zone),
            workoutDays = ProgressMath.workoutDays(sessions, sel.month, zone),
            today = today,
            selectedDay = sel.day,
            selectedDaySessions = sel.day?.let { day -> sessions.filter { ProgressMath.date(it.startedAt, zone) == day } }.orEmpty(),
            recentSessions = sessions.take(RECENT),
            records = records.take(RECENT),
            bodyWeight = weights.takeLast(CHART_POINTS),
            weightUnit = prefs.weightUnit,
            hasHistory = sessions.isNotEmpty(),
        )
    }.combine(training) { state, (trained, catalog) ->
        state.copy(muscles = ProgressMath.muscleWeek(trained, catalog, state.today, clock.zone()))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState())

    fun showMonth(delta: Long) = selection.update { CalendarSelection(it.month.plusMonths(delta), null) }

    fun selectDay(day: LocalDate) = selection.update { it.copy(day = if (it.day == day) null else day) }

    companion object {
        const val RECENT = 5
        const val CHART_POINTS = 30

        fun factory(history: HistoryRepository, measurements: MeasurementRepository, exercises: ExerciseRepository, preferences: UserPreferencesRepository) =
            viewModelFactory { initializer { ProgressViewModel(history, measurements, exercises, preferences) } }
    }
}

// ---------------------------------------------------------------- All workouts

data class HistoryListUiState(val isLoading: Boolean = true, val months: List<Pair<YearMonth, List<SessionStats>>> = emptyList())

class HistoryListViewModel(history: HistoryRepository, private val clock: Clock = Clock()) : ViewModel() {
    val uiState: StateFlow<HistoryListUiState> = history.observeCompletedSessions().map { sessions ->
        val zone = clock.zone()
        HistoryListUiState(false, sessions.groupBy { YearMonth.from(ProgressMath.date(it.startedAt, zone)) }.toList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryListUiState())

    companion object {
        fun factory(history: HistoryRepository) = viewModelFactory { initializer { HistoryListViewModel(history) } }
    }
}

// ---------------------------------------------------------------- One exercise

data class ExerciseHistoryUiState(
    val isLoading: Boolean = true,
    val name: String? = null,
    val sessions: List<ExerciseSession> = emptyList(),
    val series: ExerciseSeries? = null,
    val change: Double? = null,
    val records: List<PersonalRecord> = emptyList(),
    val weightUnit: WeightUnit = WeightUnit.KG,
)

class ExerciseHistoryViewModel(
    exerciseId: String,
    history: HistoryRepository,
    exercises: ExerciseRepository,
    preferences: UserPreferencesRepository,
    private val clock: Clock = Clock(),
) : ViewModel() {
    val uiState: StateFlow<ExerciseHistoryUiState> = combine(
        history.observeExerciseHistory(exerciseId),
        history.observeRecords(),
        exercises.observeExercises(),
        preferences.preferences,
    ) { sessions, records, catalog, prefs ->
        val series = ProgressMath.series(sessions, clock.zone())
        ExerciseHistoryUiState(
            isLoading = false,
            // The catalogue name is current; the snapshot covers exercises no longer listed.
            name = catalog.find { it.id == exerciseId }?.name ?: sessions.firstOrNull()?.exerciseName,
            sessions = sessions,
            series = series,
            change = ProgressMath.changeSinceLast(series),
            records = records.filter { it.exerciseId == exerciseId },
            weightUnit = prefs.weightUnit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseHistoryUiState())

    companion object {
        fun factory(exerciseId: String, history: HistoryRepository, exercises: ExerciseRepository, preferences: UserPreferencesRepository) =
            viewModelFactory { initializer { ExerciseHistoryViewModel(exerciseId, history, exercises, preferences) } }
    }
}

// ---------------------------------------------------------------- Measurements

data class MeasurementsUiState(
    val isLoading: Boolean = true,
    val type: MeasurementType = MeasurementType.BODY_WEIGHT,
    val entries: List<Measurement> = emptyList(),
    val latest: Map<MeasurementType, Measurement> = emptyMap(),
    val weightUnit: WeightUnit = WeightUnit.KG,
)

class MeasurementsViewModel(
    private val measurements: MeasurementRepository,
    preferences: UserPreferencesRepository,
    initialType: MeasurementType,
    private val clock: Clock = Clock(),
) : ViewModel() {
    private val type = MutableStateFlow(initialType)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MeasurementsUiState> = combine(
        type.flatMapLatest { t -> measurements.observe(t).map { t to it } },
        measurements.observeLatest(),
        preferences.preferences,
    ) { (t, entries), latest, prefs ->
        MeasurementsUiState(false, t, entries, latest, prefs.weightUnit)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MeasurementsUiState(type = initialType))

    fun select(newType: MeasurementType) {
        type.value = newType
    }

    /** [value] is already in storage units (kg, percent or cm). Returns false when implausible. */
    fun add(value: Double, measuredAt: Long = clock.now()): Boolean {
        val current = type.value
        if (!MeasurementRules.isValid(current, value)) return false
        viewModelScope.launch { measurements.add(current, value, measuredAt) }
        return true
    }

    fun delete(id: Long) = viewModelScope.launch { measurements.delete(id) }

    companion object {
        fun factory(measurements: MeasurementRepository, preferences: UserPreferencesRepository, initialType: MeasurementType) =
            viewModelFactory { initializer { MeasurementsViewModel(measurements, preferences, initialType) } }
    }
}
