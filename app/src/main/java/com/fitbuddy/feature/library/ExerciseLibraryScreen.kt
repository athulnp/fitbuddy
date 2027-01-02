package com.fitbuddy.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.EmptyState
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.PrimaryButton
import com.fitbuddy.core.designsystem.component.SecondaryButton
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.component.SupportingText
import com.fitbuddy.core.designsystem.component.ToggleChip
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.EquipmentCategory
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.MuscleGroup

@Composable
fun ExerciseLibraryScreen(
    onBack: () -> Unit,
    onOpenExercise: (String) -> Unit,
    title: String = stringResource(R.string.library_title),
    initialLocationId: Long? = null,
    initialMuscle: MuscleGroup? = null,
) {
    val container = appContainer()
    val viewModel: ExerciseLibraryViewModel = viewModel(
        factory = ExerciseLibraryViewModel.factory(
            container.exerciseRepository, container.locationRepository, container.bundledDemos::clipIds, initialLocationId, initialMuscle,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // New results start at the top; coming back from an exercise keeps the place.
    val asked = viewModel.query to state.filters
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(asked) {
        if (state.isLoading) return@LaunchedEffect
        if (shown != null && shown != asked.toString()) listState.scrollToItem(0)
        shown = asked.toString()
    }

    Column(Modifier.fillMaxSize().imePadding().testTag("screen_library")) {
        FitBuddyTopBar(title = title, onBack = onBack)
        // Search and muscles stay in reach while the list scrolls.
        SearchField(viewModel.query, viewModel::onQueryChange, Modifier.padding(horizontal = Spacing.screenGutter))
        MuscleChips(state.filters.muscles, initialMuscle, onToggle = viewModel::toggleMuscle, onAll = viewModel::clearMuscles)
        LazyColumn(
            state = listState,
            modifier = Modifier.testTag("library_list"),
            contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item(key = "filter_bar") { ResultBar(state, viewModel, onOpenFilters = { filtersOpen = true }) }
            when {
                state.isLoading -> item(key = "loading") { SupportingText(stringResource(R.string.library_loading)) }
                state.results.isEmpty() && state.alsoWorks.isEmpty() -> item(key = "empty") {
                    EmptyState(
                        stringResource(R.string.library_empty_title),
                        stringResource(R.string.library_empty_description),
                        R.drawable.ic_search,
                    ) {
                        SecondaryButton(onClick = viewModel::clearFilters, modifier = Modifier.testTag("library_clear")) {
                            Text(stringResource(R.string.library_clear_filters))
                        }
                    }
                }
                else -> {
                    items(state.results, key = { it.id }, contentType = { "exercise" }) { exercise ->
                        ExerciseRow(exercise, state.equipmentNames, Modifier.testTag("exercise_${exercise.id}")) { onOpenExercise(exercise.id) }
                    }
                    if (state.alsoWorks.isNotEmpty()) {
                        item(key = "also_works") {
                            val names = state.filters.muscles.sorted().map { stringResource(it.labelRes()) }.joinToString(", ")
                            SectionTitle(
                                stringResource(R.string.library_also_works, names.lowercase()) + " · " + state.alsoWorks.size,
                                Modifier.padding(top = Spacing.lg, bottom = Spacing.xs).testTag("library_also_works"),
                            )
                        }
                        items(state.alsoWorks, key = { it.id }, contentType = { "exercise" }) { exercise ->
                            ExerciseRow(exercise, state.equipmentNames, Modifier.testTag("exercise_${exercise.id}")) { onOpenExercise(exercise.id) }
                        }
                    }
                }
            }
        }
    }

    if (filtersOpen) FilterSheet(state, viewModel, onDismiss = { filtersOpen = false })
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.library_search)) },
        singleLine = true,
        shape = CircleShape,
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = if (query.isEmpty()) null else {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.library_clear_search))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth().testTag("library_search"),
    )
}

@Composable
private fun MuscleChips(selected: Set<MuscleGroup>, initial: MuscleGroup?, onToggle: (MuscleGroup) -> Unit, onAll: () -> Unit) {
    // Opens with the chosen muscle in view, after the one before it ("All" is item 0).
    val listState = rememberLazyListState(initial?.ordinal ?: 0)
    LazyRow(
        state = listState,
        modifier = Modifier.padding(top = Spacing.xs).testTag("library_muscles"),
        contentPadding = PaddingValues(horizontal = Spacing.screenGutter),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item(key = "all") {
            ToggleChip(stringResource(R.string.library_all_muscles), selected.isEmpty(), onAll, Modifier.testTag("filter_muscle_all"))
        }
        items(MuscleGroup.entries, key = { it.name }) { muscle ->
            ToggleChip(stringResource(muscle.labelRes()), muscle in selected, { onToggle(muscle) }, Modifier.testTag("filter_muscle_$muscle"))
        }
    }
}

/** How many there are, the way into the filters, and each filter in use with a cross to remove it. */
@Composable
private fun ResultBar(state: ExerciseLibraryUiState, viewModel: ExerciseLibraryViewModel, onOpenFilters: () -> Unit) {
    val filters = state.filters
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (state.isLoading) "" else pluralStringResource(R.plurals.library_result_count, state.results.size, state.results.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).testTag("library_count"),
            )
            TextButton(onClick = onOpenFilters, modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("library_filters")) {
                Icon(painterResource(R.drawable.ic_filter), contentDescription = null, Modifier.padding(end = Spacing.sm).size(20.dp))
                Text(
                    if (filters.activeCount > 0) stringResource(R.string.library_filters_count, filters.activeCount)
                    else stringResource(R.string.library_filters),
                )
            }
        }
        if (filters.activeCount > 0) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                val location = state.locations.find { it.id == filters.locationId }
                if (location != null) item(key = "location") { ActiveFilter(location.name) { viewModel.toggleLocation(location.id) } }
                items(filters.equipmentIds.toList(), key = { it }) { id -> ActiveFilter(state.equipmentNames[id] ?: id) { viewModel.toggleEquipment(id) } }
                items(filters.difficulties.sorted(), key = { it.name }) { level ->
                    ActiveFilter(stringResource(level.labelRes())) { viewModel.toggleDifficulty(level) }
                }
            }
        }
    }
}

@Composable
private fun ActiveFilter(label: String, onRemove: () -> Unit) {
    val description = stringResource(R.string.library_remove_filter, label)
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = { Icon(painterResource(R.drawable.ic_close), contentDescription = null, Modifier.size(16.dp)) },
        shape = CircleShape,
        colors = InputChipDefaults.inputChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.semantics { contentDescription = description },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(state: ExerciseLibraryUiState, viewModel: ExerciseLibraryViewModel, onDismiss: () -> Unit) {
    val filters = state.filters
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screenGutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            if (state.locations.isNotEmpty()) {
                FilterSection(stringResource(R.string.library_filter_location)) {
                    ChipGroup(
                        options = state.locations.map { it.id },
                        isSelected = { it == filters.locationId },
                        label = { id -> state.locations.first { it.id == id }.name },
                        onToggle = viewModel::toggleLocation,
                        testTagPrefix = "filter_location_",
                    )
                }
            }
            FilterSection(stringResource(R.string.library_filter_difficulty)) {
                ChipGroup(
                    options = Difficulty.entries,
                    isSelected = { it in filters.difficulties },
                    label = { stringResource(it.labelRes()) },
                    onToggle = viewModel::toggleDifficulty,
                    testTagPrefix = "filter_difficulty_",
                )
            }
            val groups = state.equipmentOptions.groupBy { it.category }
            // The simplest choice first: what can be done with nothing.
            (listOf(EquipmentCategory.NO_EQUIPMENT) + EquipmentCategory.entries).distinct().forEach { category ->
                val items = groups[category] ?: return@forEach
                FilterSection(stringResource(category.labelRes())) {
                    ChipGroup(
                        options = items.map { it.id },
                        isSelected = { it in filters.equipmentIds },
                        label = { id -> state.equipmentNames[id] ?: id },
                        onToggle = viewModel::toggleEquipment,
                        testTagPrefix = "filter_equipment_",
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(Spacing.screenGutter),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SecondaryButton(
                onClick = viewModel::clearSheet,
                enabled = filters.activeCount > 0,
                modifier = Modifier.heightIn(min = TouchTarget.button).testTag("library_clear_sheet"),
            ) { Text(stringResource(R.string.library_clear_filters)) }
            PrimaryButton(onClick = onDismiss, modifier = Modifier.weight(1f).testTag("library_apply")) {
                Text(pluralStringResource(R.plurals.library_show_results, state.results.size, state.results.size))
            }
        }
    }
}

@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionTitle(title)
        content()
    }
}

/** One exercise in a list: picture, name, what it trains and what it needs. */
@Composable
internal fun ExerciseRow(exercise: Exercise, equipmentNames: Map<String, String>?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FitBuddyCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            // Small bundled pictures only: lists never load remote media or animate.
            ExerciseThumbnail(exercise, Modifier.size(80.dp, 72.dp))
            Column(Modifier.weight(1f)) {
                Text(exercise.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    exercise.primaryMuscles.sorted().map { stringResource(it.labelRes()) }.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    listOfNotNull(
                        stringResource(exercise.difficulty.labelRes()),
                        equipmentNames?.let { equipmentText(exercise, it) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
