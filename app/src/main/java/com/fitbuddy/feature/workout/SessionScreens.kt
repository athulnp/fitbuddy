package com.fitbuddy.feature.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.WeightConversion
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutSession
import com.fitbuddy.domain.progress.PersonalRecord
import com.fitbuddy.domain.progress.SetPerformance
import com.fitbuddy.domain.repository.HistoryRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.WorkoutSessionRepository
import com.fitbuddy.domain.session.SessionMath
import com.fitbuddy.domain.session.SessionSummary
import com.fitbuddy.feature.library.ExerciseLibraryScreen
import com.fitbuddy.feature.planner.formatWeightNumber
import com.fitbuddy.feature.planner.unitLabel
import com.fitbuddy.feature.progress.dateOf
import com.fitbuddy.feature.progress.recordLabel
import com.fitbuddy.feature.progress.recordValue
import com.fitbuddy.feature.progress.setText
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Exercise picker for a running workout

class SessionExercisePickerViewModel(
    private val sessionId: Long,
    private val replaceSessionExerciseId: Long?,
    private val sessionRepository: WorkoutSessionRepository,
) : ViewModel() {
    private var busy = false

    /** Acts once even if the user double-taps, then reports back so the screen can close. */
    fun pick(exerciseId: String, onDone: () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                if (replaceSessionExerciseId == null) {
                    sessionRepository.addExercise(sessionId, exerciseId)
                } else {
                    sessionRepository.replaceExercise(replaceSessionExerciseId, exerciseId)
                }
            } catch (ended: IllegalArgumentException) {
                // The workout was finished in the meantime, so there is nothing to change.
            }
            onDone()
        }
    }

    companion object {
        fun factory(sessionId: Long, replaceSessionExerciseId: Long?, sessionRepository: WorkoutSessionRepository) =
            viewModelFactory { initializer { SessionExercisePickerViewModel(sessionId, replaceSessionExerciseId, sessionRepository) } }
    }
}

@Composable
fun SessionExercisePickerScreen(sessionId: Long, replaceSessionExerciseId: Long?, locationId: Long?, onDone: () -> Unit) {
    val viewModel: SessionExercisePickerViewModel = viewModel(
        key = "session_picker_${sessionId}_$replaceSessionExerciseId",
        factory = SessionExercisePickerViewModel.factory(sessionId, replaceSessionExerciseId, appContainer().workoutSessionRepository),
    )
    ExerciseLibraryScreen(
        onBack = onDone,
        onOpenExercise = { viewModel.pick(it, onDone) },
        title = stringResource(if (replaceSessionExerciseId == null) R.string.workout_picker_add else R.string.workout_picker_replace),
        initialLocationId = locationId,
    )
}

// ---------------------------------------------------------------- Summary and past workouts

data class SummaryUiState(
    val isLoading: Boolean = true,
    val session: WorkoutSession? = null,
    val summary: SessionSummary? = null,
    val records: List<PersonalRecord> = emptyList(),
    val weightUnit: WeightUnit = WeightUnit.KG,
)

/** Shared by the summary after finishing and by a workout opened from history. */
class SessionSummaryViewModel(
    sessionId: Long,
    sessionRepository: WorkoutSessionRepository,
    historyRepository: HistoryRepository,
    preferencesRepository: UserPreferencesRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    val uiState: StateFlow<SummaryUiState> = combine(
        sessionRepository.observeSession(sessionId),
        historyRepository.observeSessionRecords(sessionId),
        preferencesRepository.preferences,
    ) { session, records, preferences ->
        SummaryUiState(
            isLoading = false,
            session = session,
            summary = session?.let { SessionMath.summarize(it, clock()) },
            records = records,
            weightUnit = preferences.weightUnit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SummaryUiState())

    companion object {
        fun factory(
            sessionId: Long,
            sessionRepository: WorkoutSessionRepository,
            historyRepository: HistoryRepository,
            preferencesRepository: UserPreferencesRepository,
        ) = viewModelFactory {
            initializer { SessionSummaryViewModel(sessionId, sessionRepository, historyRepository, preferencesRepository) }
        }
    }
}

@Composable
private fun summaryViewModel(sessionId: Long): SessionSummaryViewModel {
    val container = appContainer()
    return viewModel(
        key = "summary_$sessionId",
        factory = SessionSummaryViewModel.factory(
            sessionId, container.workoutSessionRepository, container.historyRepository, container.userPreferencesRepository,
        ),
    )
}

@Composable
fun SessionSummaryScreen(sessionId: Long, onDone: () -> Unit) {
    val state by summaryViewModel(sessionId).uiState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().testTag("screen_summary")) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "title") {
                Text(stringResource(R.string.summary_title), style = MaterialTheme.typography.headlineMedium)
            }
            sessionDetails(state, onOpenExercise = null)
        }
        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.screenGutter)
                .heightIn(min = TouchTarget.workoutControl)
                .testTag("summary_done"),
        ) { Text(stringResource(R.string.summary_done)) }
    }
}

/** A finished workout from history: the same details, plus links to each exercise's history. */
@Composable
fun HistorySessionScreen(sessionId: Long, onBack: () -> Unit, onOpenExercise: (String) -> Unit) {
    val state by summaryViewModel(sessionId).uiState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().testTag("screen_history_session")) {
        FitBuddyTopBar(title = stringResource(R.string.history_session_title), onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            sessionDetails(state, onOpenExercise)
        }
    }
}

private fun LazyListScope.sessionDetails(state: SummaryUiState, onOpenExercise: ((String) -> Unit)?) {
    val session = state.session ?: return
    val summary = state.summary ?: return
    item(key = "heading") {
        Column {
            Text(
                listOfNotNull(session.planName, session.dayName).joinToString(" · ").ifEmpty { stringResource(R.string.workout_quick_title) },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                dateOf(session.startedAt).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    item(key = "stats") {
        FitBuddyCard(Modifier.testTag("summary_stats")) {
            Stat(stringResource(R.string.summary_duration), formatClock(summary.durationMillis), "summary_duration")
            Stat(stringResource(R.string.summary_exercises), summary.completedExercises.toString(), "summary_exercises")
            Stat(stringResource(R.string.summary_sets), summary.completedSets.toString(), "summary_sets")
            Stat(stringResource(R.string.summary_reps), summary.totalReps.toString(), "summary_reps")
            if (summary.totalSeconds > 0) {
                Stat(stringResource(R.string.summary_time_held), formatClock(summary.totalSeconds * 1_000L), "summary_seconds")
            }
            if (summary.volumeKg > 0) {
                Stat(
                    stringResource(R.string.summary_volume),
                    "${formatWeightNumber(WeightConversion.fromKg(summary.volumeKg, state.weightUnit))} ${unitLabel(state.weightUnit)}",
                    "summary_volume",
                )
            }
        }
    }
    item(key = "records") {
        FitBuddyCard(Modifier.testTag("summary_records")) {
            SectionTitle(stringResource(R.string.summary_records_title))
            if (state.records.isEmpty()) {
                Text(stringResource(R.string.summary_records_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.records.forEach { record ->
                Text(
                    "${record.exerciseName}: ${recordLabel(record.type)} ${recordValue(record, state.weightUnit)}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("summary_record_${record.type}"),
                )
            }
        }
    }
    item(key = "volume_note") {
        Text(stringResource(R.string.summary_volume_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    item(key = "exercises_title") { SectionTitle(stringResource(R.string.summary_exercises)) }
    items(session.exercises, key = { it.id }) { exercise ->
        val done = exercise.sets.filter { it.status == SetStatus.COMPLETED }
        val detail = if (done.isEmpty()) {
            stringResource(R.string.summary_not_done)
        } else {
            done.map { setText(SetPerformance(it.actualReps ?: 0, it.actualWeightKg, exercise.targets.measure), state.weightUnit) }.joinToString(", ")
        }
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (onOpenExercise != null) Modifier.clickable { onOpenExercise(exercise.exerciseId) } else Modifier)
                .heightIn(min = TouchTarget.minimum)
                .padding(vertical = Spacing.xs)
                .testTag("summary_exercise_${exercise.exerciseId}"),
        ) {
            Text(exercise.exerciseName, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (session.notes.isNotBlank()) {
        item(key = "notes") {
            FitBuddyCard {
                SectionTitle(stringResource(R.string.workout_notes))
                Text(session.notes)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, tag: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag(tag))
    }
}
