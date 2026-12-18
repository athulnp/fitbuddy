package com.fitbuddy.feature.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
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
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.WeightConversion
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutSession
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.WorkoutSessionRepository
import com.fitbuddy.domain.session.SessionMath
import com.fitbuddy.domain.session.SessionSummary
import com.fitbuddy.feature.library.ExerciseLibraryScreen
import com.fitbuddy.feature.planner.formatWeightNumber
import com.fitbuddy.feature.planner.unitLabel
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

// ---------------------------------------------------------------- Summary

data class SummaryUiState(
    val isLoading: Boolean = true,
    val session: WorkoutSession? = null,
    val summary: SessionSummary? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
)

class SessionSummaryViewModel(
    sessionId: Long,
    sessionRepository: WorkoutSessionRepository,
    preferencesRepository: UserPreferencesRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    val uiState: StateFlow<SummaryUiState> = combine(
        sessionRepository.observeSession(sessionId),
        preferencesRepository.preferences,
    ) { session, preferences ->
        SummaryUiState(
            isLoading = false,
            session = session,
            summary = session?.let { SessionMath.summarize(it, clock()) },
            weightUnit = preferences.weightUnit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SummaryUiState())

    companion object {
        fun factory(sessionId: Long, sessionRepository: WorkoutSessionRepository, preferencesRepository: UserPreferencesRepository) =
            viewModelFactory { initializer { SessionSummaryViewModel(sessionId, sessionRepository, preferencesRepository) } }
    }
}

@Composable
fun SessionSummaryScreen(sessionId: Long, onDone: () -> Unit) {
    val container = appContainer()
    val viewModel: SessionSummaryViewModel = viewModel(
        key = "summary_$sessionId",
        factory = SessionSummaryViewModel.factory(sessionId, container.workoutSessionRepository, container.userPreferencesRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = state.session
    val summary = state.summary
    val resources = LocalResources.current

    Column(Modifier.fillMaxSize().testTag("screen_summary")) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "title") {
                Text(stringResource(R.string.summary_title), style = MaterialTheme.typography.headlineMedium)
                Text(
                    listOfNotNull(session?.planName, session?.dayName).joinToString(" · ")
                        .ifEmpty { stringResource(R.string.workout_quick_title) },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (session != null && summary != null) {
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
                item(key = "volume_note") {
                    Text(
                        stringResource(R.string.summary_volume_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item(key = "exercises_title") { SectionTitle(stringResource(R.string.summary_exercises)) }
                items(session.exercises, key = { it.id }) { exercise ->
                    val done = exercise.sets.filter { it.status == SetStatus.COMPLETED }
                    val detail = if (done.isEmpty()) {
                        stringResource(R.string.summary_not_done)
                    } else {
                        val timed = exercise.targets.measure == Measure.SECONDS
                        done.joinToString(", ") { set ->
                            val amount = set.actualReps ?: 0
                            if (timed) resources.getString(R.string.workout_seconds_count, amount) else amount.toString()
                        }
                    }
                    Text(stringResource(R.string.summary_exercise_sets, exercise.exerciseName, detail), style = MaterialTheme.typography.bodyMedium)
                }
                if (session.notes.isNotBlank()) {
                    item(key = "notes") {
                        FitBuddyCard {
                            SectionTitle(stringResource(R.string.workout_notes))
                            Text(session.notes)
                        }
                    }
                }
                item(key = "records") {
                    Text(stringResource(R.string.summary_records), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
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

@Composable
private fun Stat(label: String, value: String, tag: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag(tag))
    }
}
