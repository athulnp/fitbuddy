package com.fitbuddy.feature.share

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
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
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.data.backup.BackupCodec
import com.fitbuddy.data.backup.Decoded
import com.fitbuddy.data.backup.DocumentFiles
import com.fitbuddy.data.backup.FileProblem
import com.fitbuddy.data.backup.FileTooLargeException
import com.fitbuddy.data.backup.SharedImport
import com.fitbuddy.data.backup.WorkoutSharing
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.repository.WorkoutPlanRepository
import com.fitbuddy.feature.backup.fileProblemText
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportWorkoutUiState(
    val loading: Boolean = true,
    val import: SharedImport? = null,
    val exerciseNames: Map<String, String> = emptyMap(),
    val nameTaken: Boolean = false,
    val problem: FileProblem? = null,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
)

class ImportWorkoutViewModel(
    private val uri: Uri,
    private val files: DocumentFiles,
    private val sharing: WorkoutSharing,
    private val plans: WorkoutPlanRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportWorkoutUiState())
    val uiState: StateFlow<ImportWorkoutUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val text = try {
            files.readText(uri, BackupCodec.MAX_SHARED_BYTES)
        } catch (_: FileTooLargeException) {
            return fail(FileProblem.TooLarge)
        } catch (_: IOException) {
            return fail(FileProblem.Unreadable)
        } catch (_: SecurityException) {
            return fail(FileProblem.Unreadable)
        }
        when (val decoded = sharing.read(text)) {
            is Decoded.Failed -> fail(decoded.problem)
            is Decoded.Ok -> {
                val name = decoded.value.workout.name.trim()
                val taken = plans.observePlans().first().any { it.name.equals(name, ignoreCase = true) }
                _uiState.value = ImportWorkoutUiState(
                    loading = false,
                    import = decoded.value,
                    exerciseNames = sharing.exerciseNames(),
                    nameTaken = taken,
                )
            }
        }
    }

    fun save(onSaved: (Long) -> Unit) {
        val import = _uiState.value.import ?: return
        if (_uiState.value.saving) return
        _uiState.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                onSaved(sharing.save(import))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }

    private fun fail(problem: FileProblem) {
        _uiState.value = ImportWorkoutUiState(loading = false, problem = problem)
    }

    companion object {
        fun factory(uri: Uri, files: DocumentFiles, sharing: WorkoutSharing, plans: WorkoutPlanRepository) = viewModelFactory {
            initializer { ImportWorkoutViewModel(uri, files, sharing, plans) }
        }
    }
}

@Composable
fun ImportWorkoutScreen(uri: String, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val container = appContainer()
    val viewModel: ImportWorkoutViewModel = viewModel(
        key = "import_$uri",
        factory = ImportWorkoutViewModel.factory(Uri.parse(uri), container.documentFiles, container.workoutSharing, container.workoutPlanRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().testTag("screen_import")) {
        FitBuddyTopBar(title = stringResource(R.string.import_title), onBack = onBack)
        if (state.loading || state.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (state.loading) {
                item(key = "loading") { Text(stringResource(R.string.import_loading)) }
            }
            state.problem?.let { problem ->
                item(key = "problem") {
                    FitBuddyCard(Modifier.testTag("import_problem")) {
                        Text(fileProblemText(problem), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            val import = state.import ?: return@LazyColumn
            val workout = import.workout
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(workout.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("import_name"))
                    Text(
                        listOf(
                            stringResource(workout.splitType.labelRes()),
                            pluralStringResource(R.plurals.plan_day_count, workout.days.size, workout.days.size),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(workout.days, key = { index, _ -> "day_$index" }) { _, day ->
                FitBuddyCard {
                    SectionTitle(day.name)
                    day.exercises.filter { it.exerciseId in state.exerciseNames }.forEach { exercise ->
                        val unit = if (exercise.measure == Measure.SECONDS) "s" else ""
                        val range = if (exercise.repsMin == exercise.repsMax) "${exercise.repsMin}" else "${exercise.repsMin}–${exercise.repsMax}"
                        Text(
                            "${state.exerciseNames.getValue(exercise.exerciseId)} · ${exercise.sets} × $range$unit",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (import.unknownExercises > 0) {
                item(key = "unknown") {
                    Text(
                        pluralStringResource(R.plurals.import_unknown_exercises, import.unknownExercises, import.unknownExercises),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("import_unknown"),
                    )
                }
            }
            if (state.nameTaken) {
                item(key = "taken") {
                    Text(stringResource(R.string.import_name_taken, workout.name), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item(key = "privacy") {
                Text(
                    stringResource(R.string.import_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.saveFailed) {
                item(key = "save_failed") { Text(stringResource(R.string.import_save_failed), color = MaterialTheme.colorScheme.error) }
            }
            item(key = "save") {
                PrimaryButton(
                    onClick = { viewModel.save(onSaved) },
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("import_save"),
                ) { Text(stringResource(if (state.saving) R.string.import_saving else R.string.import_save)) }
            }
        }
    }
}
