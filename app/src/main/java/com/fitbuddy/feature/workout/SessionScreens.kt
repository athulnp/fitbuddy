package com.fitbuddy.feature.workout

import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.fitbuddy.core.designsystem.theme.RecordGold
import com.fitbuddy.core.designsystem.component.StatTile
import com.fitbuddy.core.designsystem.component.IconBadge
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
import com.fitbuddy.core.designsystem.component.PrimaryButton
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
                IconBadge(R.drawable.ic_check, size = 64.dp, container = MaterialTheme.colorScheme.primary, tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.height(Spacing.md))
                Text(stringResource(R.string.summary_title), style = MaterialTheme.typography.headlineMedium)
            }
            sessionDetails(state, onOpenExercise = null)
        }
        PrimaryButton(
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
        val stats = buildList {
            add(Stat(stringResource(R.string.summary_duration), formatClock(summary.durationMillis), "summary_duration"))
            add(Stat(stringResource(R.string.summary_exercises), summary.completedExercises.toString(), "summary_exercises"))
            add(Stat(stringResource(R.string.summary_sets), summary.completedSets.toString(), "summary_sets"))
            add(Stat(stringResource(R.string.summary_reps), summary.totalReps.toString(), "summary_reps"))
            if (summary.totalSeconds > 0) add(Stat(stringResource(R.string.summary_time_held), formatClock(summary.totalSeconds * 1_000L), "summary_seconds"))
            if (summary.volumeKg > 0) {
                val volume = "${formatWeightNumber(WeightConversion.fromKg(summary.volumeKg, state.weightUnit))} ${unitLabel(state.weightUnit)}"
                add(Stat(stringResource(R.string.summary_volume), volume, "summary_volume"))
            }
        }
        Column(Modifier.testTag("summary_stats"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            stats.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    pair.forEach { stat -> StatTile(stat.value, stat.label, valueTag = stat.tag) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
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
                Row(
                    Modifier.padding(top = Spacing.md).semantics(mergeDescendants = true) { }.testTag("summary_record_${record.type}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    IconBadge(R.drawable.ic_trophy, size = 40.dp, container = RecordGold.copy(alpha = 0.16f), tint = RecordGold)
                    Column(Modifier.weight(1f)) {
                        Text(record.exerciseName, style = MaterialTheme.typography.titleSmall)
                        Text(recordLabel(record.type), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(recordValue(record, state.weightUnit), style = MaterialTheme.typography.titleMedium)
                }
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

private class Stat(val label: String, val value: String, val tag: String)
