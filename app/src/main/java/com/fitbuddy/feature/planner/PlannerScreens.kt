package com.fitbuddy.feature.planner

import com.fitbuddy.core.designsystem.component.PrimaryButton
import com.fitbuddy.feature.library.ExerciseThumbnail
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.core.designsystem.component.SecondaryButton
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WeightConversion
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.planner.TargetError
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.feature.library.ExerciseLibraryScreen
import com.fitbuddy.feature.share.WorkoutShareSheet
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import android.widget.Toast
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Plan editor

@Composable
fun PlanEditorScreen(
    planId: Long,
    onBack: () -> Unit,
    onOpenDay: (Long) -> Unit,
    onOpenPlan: (Long) -> Unit,
) {
    val container = appContainer()
    val viewModel: PlanEditorViewModel = viewModel(
        key = "plan_$planId",
        factory = PlanEditorViewModel.factory(
            planId, container.workoutPlanRepository, container.exerciseRepository, container.locationRepository,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val share: () -> Unit = {
        scope.launch {
            val file = container.workoutSharing.export(planId)
            if (file == null) {
                Toast.makeText(context, resources.getString(R.string.share_failed), Toast.LENGTH_SHORT).show()
            } else {
                val uri = WorkoutShareSheet.prepare(context, file)
                WorkoutShareSheet.open(context, uri, file.planName, resources.getString(R.string.plan_share))
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding().testTag("screen_plan")) {
        FitBuddyTopBar(
            title = stringResource(R.string.plan_edit_title),
            onBack = onBack,
            actions = {
                if (state.plan != null) {
                    IconButton(onClick = share, modifier = Modifier.testTag("plan_share")) {
                        Icon(painterResource(R.drawable.ic_share), stringResource(R.string.plan_share))
                    }
                    IconButton(
                        onClick = { viewModel.duplicate({ resources.getString(R.string.plan_copy_name, it) }, onOpenPlan) },
                        modifier = Modifier.testTag("plan_duplicate"),
                    ) { Icon(painterResource(R.drawable.ic_copy), stringResource(R.string.plan_duplicate)) }
                    IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("plan_delete")) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.plan_delete))
                    }
                }
            },
        )
        val plan = state.plan
        if (state.isLoading) return@Column
        if (plan == null) {
            Message(stringResource(R.string.plan_not_found))
            return@Column
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "name") {
                NameField(
                    value = viewModel.name.orEmpty(),
                    label = stringResource(R.string.plan_name),
                    onValueChange = viewModel::onNameChange,
                    testTag = "plan_name",
                )
            }
            item(key = "days_title") { SectionTitle(stringResource(R.string.plan_days)) }
            itemsIndexed(state.days, key = { _, day -> "day_${day.id}" }) { index, day ->
                ReorderableCard(
                    onClick = { onOpenDay(day.id) },
                    canMoveUp = index > 0,
                    canMoveDown = index < state.days.lastIndex,
                    onMove = { viewModel.moveDay(day.id, it) },
                    testTag = "day_row_${day.name}",
                ) {
                    Text(day.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = listOf(
                            pluralStringResource(R.plurals.day_exercise_count, day.exerciseCount, day.exerciseCount),
                            stringResource(R.string.day_minutes, day.minutes),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (day.muscles.isNotEmpty()) {
                        Text(
                            stringResource(R.string.day_works, muscleList(day.muscles)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (state.days.size < WorkoutRules.MAX_DAYS_PER_PLAN) {
                item(key = "add_day") {
                    SecondaryButton(
                        onClick = { viewModel.addDay { number -> resources.getString(R.string.plan_day_default, number) } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("plan_add_day"),
                    ) { Text(stringResource(R.string.plan_add_day)) }
                }
            }
            item(key = "split") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(stringResource(R.string.plan_split), style = MaterialTheme.typography.titleSmall)
                    ChipGroup(
                        options = SplitType.entries,
                        isSelected = { it == plan.splitType },
                        label = { stringResource(it.labelRes()) },
                        onToggle = viewModel::setSplit,
                    )
                }
            }
            if (state.locations.isNotEmpty()) {
                item(key = "location") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(stringResource(R.string.plan_location), style = MaterialTheme.typography.titleSmall)
                        ChipGroup(
                            options = listOf<Long?>(null) + state.locations.map { it.id },
                            isSelected = { it == plan.locationId },
                            label = { id -> state.locations.find { it.id == id }?.name ?: stringResource(R.string.plan_location_any) },
                            onToggle = viewModel::setLocation,
                        )
                    }
                }
            }
            autosaveNote()
        }
    }

    if (confirmDelete && state.plan != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.plan_delete),
            message = stringResource(R.string.plan_delete_confirm, state.plan!!.name),
            onConfirm = {
                confirmDelete = false
                viewModel.delete(onBack)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

// ---------------------------------------------------------------- Workout day editor

@Composable
fun WorkoutDayScreen(
    dayId: Long,
    onBack: () -> Unit,
    onAddExercise: (locationId: Long?) -> Unit,
    onOpenDay: (Long) -> Unit,
    onOpenExercise: (String) -> Unit,
    onStartWorkout: (sessionId: Long) -> Unit,
) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val viewModel: WorkoutDayViewModel = viewModel(
        key = "day_$dayId",
        factory = WorkoutDayViewModel.factory(
            dayId,
            container.workoutPlanRepository,
            container.exerciseRepository,
            container.locationRepository,
            container.userPreferencesRepository,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val resources = LocalResources.current

    Column(Modifier.fillMaxSize().imePadding().testTag("screen_day")) {
        FitBuddyTopBar(
            title = viewModel.name.orEmpty(),
            onBack = onBack,
            actions = {
                if (state.day != null) {
                    IconButton(
                        onClick = { viewModel.duplicate({ resources.getString(R.string.plan_copy_name, it) }, onOpenDay) },
                        modifier = Modifier.testTag("day_duplicate"),
                    ) { Icon(painterResource(R.drawable.ic_copy), stringResource(R.string.day_duplicate)) }
                    IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("day_delete")) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.day_delete))
                    }
                }
            },
        )
        if (state.isLoading) return@Column
        if (state.day == null) {
            Message(stringResource(R.string.day_not_found))
            return@Column
        }
        LazyColumn(
            modifier = Modifier.testTag("day_content"),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "name") {
                NameField(
                    value = viewModel.name.orEmpty(),
                    label = stringResource(R.string.day_name),
                    onValueChange = viewModel::onNameChange,
                    testTag = "day_name",
                )
            }
            item(key = "summary") {
                Column {
                    Text(
                        text = listOf(
                            pluralStringResource(R.plurals.day_exercise_count, state.rows.size, state.rows.size),
                            stringResource(R.string.day_minutes, state.minutes),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.testTag("day_summary"),
                    )
                    if (state.muscles.isNotEmpty()) {
                        Text(
                            stringResource(R.string.day_works, muscleList(state.muscles)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (state.rows.isNotEmpty()) {
                item(key = "start") {
                    // Opens the running workout instead if one is in progress.
                    PrimaryButton(
                        onClick = { scope.launch { onStartWorkout(container.workoutSessionRepository.startFromDay(dayId)) } },
                        modifier = Modifier.fillMaxWidth().testTag("day_start"),
                        icon = R.drawable.ic_play,
                    ) { Text(stringResource(R.string.workout_start)) }
                }
            }
            val location = state.location
            if (location != null && state.unavailable.isNotEmpty()) {
                item(key = "unavailable") {
                    FitBuddyCard {
                        Text(
                            stringResource(R.string.day_unavailable, location.name, state.unavailable.joinToString(", ")),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            if (state.rows.isEmpty()) {
                item(key = "empty") { Text(stringResource(R.string.day_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            itemsIndexed(state.rows, key = { _, row -> "planned_${row.planned.id}" }) { index, row ->
                val exerciseName = row.exercise?.name ?: row.planned.exerciseId
                ReorderableCard(
                    onClick = { editingId = row.planned.id },
                    canMoveUp = index > 0,
                    canMoveDown = index < state.rows.lastIndex,
                    onMove = { viewModel.move(row.planned.id, it) },
                    testTag = "planned_${row.planned.exerciseId}",
                    leading = { row.exercise?.let { ExerciseThumbnail(it, Modifier.size(72.dp)) } },
                    trailing = {
                        IconButton(onClick = { viewModel.remove(row.planned.id) }, modifier = Modifier.testTag("remove_${row.planned.exerciseId}")) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.exercise_remove, exerciseName))
                        }
                    },
                ) {
                    Text(exerciseName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        targetsText(row.planned.targets, state.weightUnit),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "add_exercise") {
                if (state.canAddExercise) {
                    SecondaryButton(
                        onClick = { onAddExercise(state.location?.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("day_add_exercise"),
                    ) { Text(stringResource(R.string.day_add_exercise)) }
                } else {
                    Text(stringResource(R.string.day_limit, WorkoutRules.MAX_EXERCISES_PER_DAY))
                }
            }
            autosaveNote()
        }
    }

    val editing = state.rows.find { it.planned.id == editingId }
    if (editing != null) {
        TargetsDialog(
            exerciseName = editing.exercise?.name ?: editing.planned.exerciseId,
            initial = editing.planned.targets,
            unit = state.weightUnit,
            onOpenExercise = { onOpenExercise(editing.planned.exerciseId) },
            onDismiss = { editingId = null },
            onSave = { targets -> if (viewModel.updateTargets(editing.planned.id, targets)) editingId = null },
        )
    }

    if (confirmDelete && state.day != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.day_delete),
            message = stringResource(R.string.day_delete_confirm, state.day!!.name),
            onConfirm = {
                confirmDelete = false
                viewModel.delete(onBack)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Library in picking mode: tapping an exercise adds it to the day and closes the picker. */
@Composable
fun ExercisePickerScreen(dayId: Long, locationId: Long?, onDone: () -> Unit) {
    val viewModel: ExercisePickerViewModel = viewModel(
        key = "picker_$dayId",
        factory = ExercisePickerViewModel.factory(dayId, appContainer().workoutPlanRepository, appContainer().exerciseRepository),
    )
    ExerciseLibraryScreen(
        onBack = onDone,
        onOpenExercise = { viewModel.add(it, onDone) },
        title = stringResource(R.string.picker_title),
        initialLocationId = locationId,
    )
}

// ---------------------------------------------------------------- Targets dialog

/** Text fields hold raw input so partial entries ("", "1.") can be typed; values are checked on save. */
@Composable
private fun TargetsDialog(
    exerciseName: String,
    initial: ExerciseTargets,
    unit: WeightUnit,
    onOpenExercise: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (ExerciseTargets) -> Unit,
) {
    var sets by rememberSaveable { mutableStateOf(initial.sets) }
    var repsMin by rememberSaveable { mutableStateOf(initial.repsMin.toString()) }
    var repsMax by rememberSaveable { mutableStateOf(initial.repsMax.toString()) }
    var weight by rememberSaveable {
        mutableStateOf(initial.targetWeightKg?.let { formatWeightNumber(WeightConversion.fromKg(it, unit)) }.orEmpty())
    }
    var rest by rememberSaveable { mutableStateOf(initial.restSeconds) }

    val weightValue = weight.replace(',', '.').toDoubleOrNull()
    val targets = ExerciseTargets(
        sets = sets,
        repsMin = repsMin.toIntOrNull() ?: 0,
        repsMax = repsMax.toIntOrNull() ?: 0,
        targetWeightKg = if (weight.isBlank()) null else weightValue?.let { WeightConversion.toKg(it, unit) } ?: -1.0,
        restSeconds = rest,
        measure = initial.measure,
    )
    val errors = WorkoutRules.validate(targets)
    val timed = initial.measure == Measure.SECONDS

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(exerciseName) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                item {
                    TextButton(onClick = onOpenExercise) { Text(stringResource(R.string.library_open_exercise)) }
                }
                item {
                    Text(stringResource(R.string.targets_sets), style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { sets = (sets - 1).coerceAtLeast(WorkoutRules.SETS.first) }, modifier = Modifier.testTag("sets_minus")) {
                            Text("−", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(sets.toString(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("sets_value"))
                        IconButton(onClick = { sets = (sets + 1).coerceAtMost(WorkoutRules.SETS.last) }, modifier = Modifier.testTag("sets_plus")) {
                            Text("+", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        NumberField(repsMin, { repsMin = it.filter(Char::isDigit).take(3) }, stringResource(if (timed) R.string.targets_seconds_min else R.string.targets_reps_min), "reps_min", Modifier.weight(1f))
                        NumberField(repsMax, { repsMax = it.filter(Char::isDigit).take(3) }, stringResource(if (timed) R.string.targets_seconds_max else R.string.targets_reps_max), "reps_max", Modifier.weight(1f))
                    }
                    if (TargetError.REPS in errors || TargetError.REP_RANGE in errors) {
                        ErrorText(stringResource(if (timed) R.string.targets_error_seconds else R.string.targets_error_reps))
                    }
                }
                item {
                    OutlinedTextField(
                        value = weight,
                        onValueChange = { value -> weight = value.filter { it.isDigit() || it == '.' || it == ',' }.take(6) },
                        label = { Text(stringResource(R.string.targets_weight, unitLabel(unit))) },
                        singleLine = true,
                        isError = TargetError.WEIGHT in errors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("target_weight"),
                    )
                    if (TargetError.WEIGHT in errors) ErrorText(stringResource(R.string.targets_error_weight))
                }
                item {
                    Text(stringResource(R.string.targets_rest), style = MaterialTheme.typography.titleSmall)
                    ChipGroup(
                        options = (WorkoutRules.REST_OPTIONS + rest).distinct().sorted(),
                        isSelected = { it == rest },
                        label = { restText(it) },
                        onToggle = { rest = it },
                        testTagPrefix = "rest_",
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(targets) }, enabled = errors.isEmpty(), modifier = Modifier.testTag("targets_save")) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// ---------------------------------------------------------------- Shared pieces

@Composable
private fun NumberField(value: String, onValueChange: (String) -> Unit, label: String, testTag: String, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.testTag(testTag),
    )
}

@Composable
private fun NameField(value: String, label: String, onValueChange: (String) -> Unit, testTag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = value.isBlank(),
        supportingText = if (value.isBlank()) {
            { Text(stringResource(R.string.plan_name_error)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    )
}

@Composable
private fun ReorderableCard(
    onClick: () -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    testTag: String,
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    FitBuddyCard(Modifier.testTag(testTag)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(onClick = onClick).heightIn(min = 72.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                leading()
                Column(Modifier.weight(1f)) { content() }
            }
            Column {
                IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
                    Icon(painterResource(R.drawable.ic_arrow_up), stringResource(R.string.action_move_up))
                }
                IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
                    Icon(painterResource(R.drawable.ic_arrow_down), stringResource(R.string.action_move_down))
                }
            }
            trailing()
        }
    }
}

@Composable
private fun ConfirmDeleteDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm_delete")) {
                Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun Message(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Spacing.screenGutter))
}

@Composable
private fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

private fun LazyListScope.autosaveNote() {
    item(key = "autosave") {
        Text(
            stringResource(R.string.plan_autosave),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
