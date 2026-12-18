package com.fitbuddy.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget

@Composable
fun ExerciseDetailScreen(exerciseId: String, onBack: () -> Unit, onOpenExercise: (String) -> Unit, onOpenHistory: (String) -> Unit) {
    val container = appContainer()
    val viewModel: ExerciseDetailViewModel = viewModel(
        key = exerciseId,
        factory = ExerciseDetailViewModel.factory(exerciseId, container.exerciseRepository, container.locationRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exercise = state.exercise

    Column(Modifier.fillMaxSize().testTag("screen_exercise")) {
        FitBuddyTopBar(title = stringResource(R.string.exercise_title), onBack = onBack)
        if (state.isLoading) return@Column
        if (exercise == null) {
            Text(
                stringResource(R.string.exercise_not_found),
                modifier = Modifier.padding(Spacing.screenGutter),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        LazyColumn(
            modifier = Modifier.testTag("exercise_content"),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "header") {
                Column {
                    Text(
                        exercise.name,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        exercise.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "demo") {
                // Shown first: the illustration always works offline; media only loads when asked.
                ExerciseDemoCard(exercise.id, exercise.name, exercise.movementPattern)
            }
            item(key = "history") {
                OutlinedButton(
                    onClick = { onOpenHistory(exercise.id) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("exercise_history"),
                ) { Text(stringResource(R.string.history_open_exercise)) }
            }
            item(key = "muscles") {
                FitBuddyCard { MuscleMap(exercise.primaryMuscles, exercise.secondaryMuscles) }
            }
            item(key = "facts") {
                FitBuddyCard {
                    Fact(stringResource(R.string.exercise_movement), stringResource(exercise.movementPattern.labelRes()))
                    Fact(stringResource(R.string.exercise_difficulty), stringResource(exercise.difficulty.labelRes()))
                    Fact(
                        stringResource(R.string.exercise_equipment),
                        state.equipmentNames.joinToString(", ").ifEmpty { stringResource(R.string.library_no_equipment) },
                    )
                    Fact(
                        stringResource(R.string.exercise_available_at),
                        state.availableAt.joinToString(", ").ifEmpty { stringResource(R.string.exercise_available_nowhere) },
                    )
                }
            }
            item(key = "how_to") {
                TextSection(stringResource(R.string.exercise_how_to), exercise.instructions, numbered = true)
            }
            if (exercise.commonMistakes.isNotEmpty()) {
                item(key = "mistakes") {
                    TextSection(stringResource(R.string.exercise_mistakes), exercise.commonMistakes, numbered = false)
                }
            }
            item(key = "safety") {
                TextSection(
                    stringResource(R.string.exercise_safety),
                    exercise.safetyNotes + stringResource(R.string.exercise_safety_disclaimer),
                    numbered = false,
                )
            }
            if (state.alternatives.isNotEmpty()) {
                item(key = "alternatives_title") { SectionTitle(stringResource(R.string.exercise_alternatives)) }
                items(state.alternatives, key = { "alt_${it.id}" }) { alternative ->
                    FitBuddyCard(
                        Modifier
                            .clickable { onOpenExercise(alternative.id) }
                            .testTag("alternative_${alternative.id}"),
                    ) {
                        Text(alternative.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(alternative.difficulty.labelRes()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(Modifier.padding(bottom = Spacing.sm)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun TextSection(title: String, lines: List<String>, numbered: Boolean) {
    FitBuddyCard {
        SectionTitle(title)
        Spacer(Modifier.height(Spacing.sm))
        lines.forEachIndexed { index, line ->
            Row(Modifier.padding(vertical = Spacing.xs)) {
                Text(
                    if (numbered) "${index + 1}." else "•",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
