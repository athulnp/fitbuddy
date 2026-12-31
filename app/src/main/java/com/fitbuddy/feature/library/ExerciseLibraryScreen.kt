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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.component.ToggleChip
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.MuscleGroup

@Composable
fun ExerciseLibraryScreen(
    onBack: () -> Unit,
    onOpenExercise: (String) -> Unit,
    title: String = stringResource(R.string.library_title),
    initialLocationId: Long? = null,
) {
    val container = appContainer()
    val viewModel: ExerciseLibraryViewModel = viewModel(
        factory = ExerciseLibraryViewModel.factory(
            container.exerciseRepository, container.locationRepository, container.bundledDemos::clipIds, initialLocationId,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    Column(Modifier.fillMaxSize().imePadding().testTag("screen_library")) {
        FitBuddyTopBar(title = title, onBack = onBack)
        LazyColumn(
            modifier = Modifier.testTag("library_list"),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = viewModel.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = { Text(stringResource(R.string.library_search)) },
                    singleLine = true,
                    trailingIcon = if (viewModel.query.isEmpty()) null else {
                        { TextButton(onClick = { viewModel.onQueryChange("") }) { Text(stringResource(R.string.library_clear_search)) } }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().testTag("library_search"),
                )
            }
            item(key = "filter_bar") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { filtersOpen = !filtersOpen }, modifier = Modifier.testTag("library_filters")) {
                        Text(
                            when {
                                filtersOpen -> stringResource(R.string.library_hide_filters)
                                state.filters.activeCount > 0 ->
                                    stringResource(R.string.library_filters_count, state.filters.activeCount)
                                else -> stringResource(R.string.library_filters)
                            },
                        )
                    }
                    ToggleChip(
                        label = stringResource(R.string.library_filter_video),
                        selected = state.filters.videoOnly,
                        onClick = viewModel::toggleVideoOnly,
                        modifier = Modifier.testTag("filter_video"),
                    )
                    Spacer(Modifier.weight(1f))
                    if (!state.isLoading) {
                        Text(
                            text = pluralStringResource(R.plurals.library_result_count, state.results.size, state.results.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("library_count"),
                        )
                    }
                }
            }
            if (filtersOpen) {
                item(key = "filters") { FilterPanel(state, viewModel) }
            }
            when {
                state.isLoading -> item(key = "loading") {
                    Text(stringResource(R.string.library_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.results.isEmpty() -> item(key = "empty") {
                    FitBuddyCard {
                        SectionTitle(stringResource(R.string.library_empty_title))
                        Text(
                            stringResource(R.string.library_empty_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = viewModel::clearFilters, modifier = Modifier.testTag("library_clear")) {
                            Text(stringResource(R.string.library_clear_filters))
                        }
                    }
                }
                else -> items(state.results, key = { it.id }) { exercise ->
                    ExerciseRow(exercise, state.equipmentNames) { onOpenExercise(exercise.id) }
                }
            }
            if (state.hiddenWithoutVideo > 0) {
                item(key = "without_video") {
                    TextButton(onClick = viewModel::toggleVideoOnly, modifier = Modifier.testTag("library_show_all")) {
                        Text(pluralStringResource(R.plurals.library_show_without_video, state.hiddenWithoutVideo, state.hiddenWithoutVideo))
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPanel(state: ExerciseLibraryUiState, viewModel: ExerciseLibraryViewModel) {
    val filters = state.filters
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (state.locations.isNotEmpty()) {
            FilterTitle(stringResource(R.string.library_filter_location))
            ChipGroup(
                options = state.locations.map { it.id },
                isSelected = { it == filters.locationId },
                label = { id -> state.locations.first { it.id == id }.name },
                onToggle = viewModel::toggleLocation,
                testTagPrefix = "filter_location_",
            )
        }
        FilterTitle(stringResource(R.string.library_filter_muscle))
        ChipGroup(
            options = MuscleGroup.entries,
            isSelected = { it in filters.muscles },
            label = { stringResource(it.labelRes()) },
            onToggle = viewModel::toggleMuscle,
            testTagPrefix = "filter_muscle_",
        )
        FilterTitle(stringResource(R.string.library_filter_equipment))
        ChipGroup(
            options = state.equipmentOptions.map { it.id },
            isSelected = { it in filters.equipmentIds },
            label = { id -> state.equipmentNames[id] ?: id },
            onToggle = viewModel::toggleEquipment,
            testTagPrefix = "filter_equipment_",
        )
        FilterTitle(stringResource(R.string.library_filter_difficulty))
        ChipGroup(
            options = Difficulty.entries,
            isSelected = { it in filters.difficulties },
            label = { stringResource(it.labelRes()) },
            onToggle = viewModel::toggleDifficulty,
            testTagPrefix = "filter_difficulty_",
        )
        if (filters.activeCount > 0) {
            TextButton(onClick = viewModel::clearFilters) { Text(stringResource(R.string.library_clear_filters)) }
        }
    }
}

@Composable
private fun FilterTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun ExerciseRow(exercise: Exercise, equipmentNames: Map<String, String>, onClick: () -> Unit) {
    FitBuddyCard(Modifier.clickable(onClick = onClick).testTag("exercise_${exercise.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Small bundled pictures only: lists never load remote media or animate.
            ExerciseThumbnail(exercise, Modifier.width(72.dp).height(64.dp))
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = (exercise.primaryMuscles.sorted().map { stringResource(it.labelRes()) } +
                        stringResource(exercise.difficulty.labelRes())).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = equipmentText(exercise, equipmentNames),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun equipmentText(exercise: Exercise, equipmentNames: Map<String, String>): String =
    if (exercise.isBodyweight) {
        stringResource(R.string.library_no_equipment)
    } else {
        exercise.equipmentIds.map { equipmentNames[it] ?: it }.sorted().joinToString(", ")
    }
