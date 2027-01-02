package com.fitbuddy.feature.library

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ActionCard
import com.fitbuddy.core.designsystem.component.EmptyState
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionHeader
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.component.SupportingText
import com.fitbuddy.core.designsystem.component.Tag
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.domain.model.MuscleGroup

/** Items above the steps: demonstration, then name. Once both are gone the bar shows the name. */
private const val NAME_ITEM = 1

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetailScreen(
    exerciseId: String,
    onBack: () -> Unit,
    onOpenExercise: (String) -> Unit,
    onOpenHistory: (String) -> Unit,
    onOpenMuscle: (MuscleGroup) -> Unit,
) {
    val container = appContainer()
    val viewModel: ExerciseDetailViewModel = viewModel(
        key = exerciseId,
        factory = ExerciseDetailViewModel.factory(exerciseId, container.exerciseRepository, container.locationRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exercise = state.exercise
    val listState = rememberLazyListState()
    val nameGone by remember { derivedStateOf { listState.firstVisibleItemIndex > NAME_ITEM } }

    Column(Modifier.fillMaxSize().testTag("screen_exercise")) {
        FitBuddyTopBar(title = if (nameGone && exercise != null) exercise.name else stringResource(R.string.exercise_title), onBack = onBack)
        if (state.isLoading) return@Column
        if (exercise == null) {
            EmptyState(
                stringResource(R.string.exercise_title),
                stringResource(R.string.exercise_not_found),
                R.drawable.ic_search,
                Modifier.padding(Spacing.screenGutter),
            )
            return@Column
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.testTag("exercise_content"),
            contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "demo") {
                // Shown first: the built-in demonstration always works offline; media only loads when asked.
                ExerciseDemoCard(exercise.id, exercise.name, exercise.movementPattern)
            }
            item(key = "header") {
                Column(Modifier.padding(vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        exercise.name,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    SupportingText(exercise.description)
                    FlowRow(
                        Modifier.padding(top = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Tag(stringResource(exercise.difficulty.labelRes()))
                        Tag(stringResource(exercise.movementPattern.labelRes()))
                        state.equipmentNames.ifEmpty { listOf(stringResource(R.string.library_no_equipment)) }.forEach { Tag(it) }
                    }
                    Row(
                        Modifier.padding(top = Spacing.xs).semantics(mergeDescendants = true) { },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_pin),
                            contentDescription = null,
                            tint = if (state.availableAt.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        SupportingText(
                            if (state.availableAt.isEmpty()) stringResource(R.string.exercise_available_nowhere)
                            else stringResource(R.string.exercise_available_at) + ": " + state.availableAt.joinToString(", "),
                        )
                    }
                }
            }
            item(key = "how_to") { StepsCard(stringResource(R.string.exercise_how_to), exercise.instructions) }
            item(key = "muscles") {
                FitBuddyCard(Modifier.testTag("muscles_card")) {
                    SectionTitle(stringResource(R.string.exercise_muscles))
                    Spacer(Modifier.height(Spacing.md))
                    MuscleMap(exercise.primaryMuscles, exercise.secondaryMuscles, onMuscle = onOpenMuscle)
                }
            }
            if (exercise.commonMistakes.isNotEmpty()) {
                item(key = "mistakes") {
                    NotesCard(stringResource(R.string.exercise_mistakes), exercise.commonMistakes, R.drawable.ic_close, error = true)
                }
            }
            item(key = "safety") {
                NotesCard(
                    stringResource(R.string.exercise_safety),
                    exercise.safetyNotes + stringResource(R.string.exercise_safety_disclaimer),
                    R.drawable.ic_info,
                )
            }
            item(key = "history") {
                ActionCard(
                    title = stringResource(R.string.history_open_exercise),
                    description = null,
                    actionLabel = stringResource(R.string.history_open_exercise),
                    icon = R.drawable.ic_history,
                    onClick = { onOpenHistory(exercise.id) },
                    modifier = Modifier.testTag("exercise_history"),
                )
            }
            if (state.alternatives.isNotEmpty()) {
                item(key = "alternatives_title") { SectionHeader(stringResource(R.string.exercise_alternatives)) }
                items(state.alternatives, key = { "alt_${it.id}" }) { alternative ->
                    ExerciseRow(alternative, equipmentNames = null, Modifier.testTag("alternative_${alternative.id}")) { onOpenExercise(alternative.id) }
                }
            }
        }
    }
}

@Composable
private fun StepsCard(title: String, steps: List<String>) {
    FitBuddyCard {
        SectionTitle(title)
        steps.forEachIndexed { index, step ->
            Row(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Box(
                    Modifier.size(28.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${index + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(step, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun NotesCard(title: String, lines: List<String>, @DrawableRes icon: Int, error: Boolean = false) {
    FitBuddyCard {
        SectionTitle(title)
        lines.forEach { line ->
            Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp).size(18.dp),
                )
                Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}
