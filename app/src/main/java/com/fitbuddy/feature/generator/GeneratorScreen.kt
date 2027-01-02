package com.fitbuddy.feature.generator

import com.fitbuddy.feature.library.ExerciseThumbnail
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.core.designsystem.component.PrimaryButton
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
import com.fitbuddy.domain.generator.GeneratedPlan
import com.fitbuddy.domain.generator.GenerationNote
import com.fitbuddy.domain.generator.GenerationResult
import com.fitbuddy.domain.generator.GenerationWarning
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.feature.library.MusclePicker
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.planner.ScheduleWarning
import com.fitbuddy.domain.planner.WorkoutDuration
import com.fitbuddy.domain.validation.ProfileRules
import com.fitbuddy.feature.planner.muscleList
import com.fitbuddy.feature.planner.targetsText
import java.time.format.TextStyle
import java.util.Locale

private val MINUTE_OPTIONS = listOf(20, 30, 45, 60, 75, 90)
private const val BODYWEIGHT_ONLY = -1L

/** Index of the first result item: the form above it has nine items. */
private const val FIRST_RESULT_ITEM = 9

@Composable
fun GeneratorScreen(onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val container = appContainer()
    val viewModel: GeneratorViewModel = viewModel(
        factory = GeneratorViewModel.factory(
            container.workoutPlanRepository,
            container.exerciseRepository,
            container.locationRepository,
            container.userProfileRepository,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val listState = rememberLazyListState()
    // Results appear below the form; bring them into view when a fresh one arrives.
    val hasResult = state.result != null
    LaunchedEffect(hasResult) { if (hasResult) listState.animateScrollToItem(FIRST_RESULT_ITEM) }

    Column(Modifier.fillMaxSize().testTag("screen_generator")) {
        FitBuddyTopBar(title = stringResource(R.string.generator_title), onBack = onBack)
        val form = state.form ?: return@Column
        LazyColumn(
            state = listState,
            modifier = Modifier.testTag("generator_list"),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "intro") {
                Text(
                    stringResource(R.string.generator_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item(key = "goal") {
                FormSection(stringResource(R.string.generator_goal)) {
                    ChipGroup(
                        options = FitnessGoal.entries,
                        isSelected = { it == form.goal },
                        label = { stringResource(it.labelRes()) },
                        onToggle = { goal -> viewModel.updateForm { it.copy(goal = goal) } },
                        testTagPrefix = "gen_goal_",
                    )
                }
            }
            item(key = "experience") {
                FormSection(stringResource(R.string.generator_experience)) {
                    ChipGroup(
                        options = ExperienceLevel.entries,
                        isSelected = { it == form.experience },
                        label = { stringResource(it.labelRes()) },
                        onToggle = { level -> viewModel.updateForm { it.copy(experience = level) } },
                        testTagPrefix = "gen_experience_",
                    )
                }
            }
            item(key = "location") {
                FormSection(stringResource(R.string.generator_location)) {
                    ChipGroup(
                        options = state.locations.map { it.id } + BODYWEIGHT_ONLY,
                        isSelected = { it == (form.locationId ?: BODYWEIGHT_ONLY) },
                        label = { id ->
                            state.locations.find { it.id == id }?.name ?: stringResource(R.string.generator_bodyweight_only)
                        },
                        onToggle = { id -> viewModel.updateForm { it.copy(locationId = id.takeIf { id != BODYWEIGHT_ONLY }) } },
                        testTagPrefix = "gen_location_",
                    )
                }
            }
            item(key = "sessions") {
                FormSection(stringResource(R.string.generator_sessions_title)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SecondaryButton(
                            onClick = { viewModel.updateForm { it.copy(sessionsPerWeek = it.sessionsPerWeek - 1) } },
                            enabled = form.sessionsPerWeek > ProfileRules.DAYS_PER_WEEK.first,
                            modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("gen_sessions_minus"),
                        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
                        Text(
                            pluralStringResource(R.plurals.generator_sessions, form.sessionsPerWeek, form.sessionsPerWeek),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).padding(horizontal = Spacing.md).testTag("gen_sessions_value"),
                        )
                        SecondaryButton(
                            onClick = { viewModel.updateForm { it.copy(sessionsPerWeek = it.sessionsPerWeek + 1) } },
                            enabled = form.sessionsPerWeek < ProfileRules.DAYS_PER_WEEK.last,
                            modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("gen_sessions_plus"),
                        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                    }
                }
            }
            item(key = "minutes") {
                FormSection(stringResource(R.string.generator_minutes)) {
                    ChipGroup(
                        options = (MINUTE_OPTIONS + form.sessionMinutes).distinct().sorted(),
                        isSelected = { it == form.sessionMinutes },
                        label = { stringResource(R.string.generator_minutes_value, it) },
                        onToggle = { minutes -> viewModel.updateForm { it.copy(sessionMinutes = minutes) } },
                        testTagPrefix = "gen_minutes_",
                    )
                }
            }
            item(key = "avoid") {
                FormSection(stringResource(R.string.generator_avoid), stringResource(R.string.generator_avoid_hint)) {
                    ChipGroup(
                        options = MovementPattern.entries,
                        isSelected = { it in form.avoidedMovements },
                        label = { stringResource(it.labelRes()) },
                        onToggle = { pattern -> viewModel.updateForm { it.copy(avoidedMovements = it.avoidedMovements.toggle(pattern)) } },
                        testTagPrefix = "gen_avoid_",
                    )
                }
            }
            item(key = "focus") {
                FormSection(stringResource(R.string.generator_focus)) {
                    MusclePicker(
                        options = MuscleGroup.entries - MuscleGroup.FULL_BODY,
                        selected = form.focusMuscles,
                        onToggle = { muscle -> viewModel.updateForm { it.copy(focusMuscles = it.focusMuscles.toggle(muscle)) } },
                        testTagPrefix = "gen_focus_",
                    )
                }
            }
            item(key = "generate") {
                PrimaryButton(
                    onClick = viewModel::generate,
                    enabled = !state.isGenerating && state.exercises.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("gen_generate"),
                ) { Text(stringResource(R.string.generator_generate)) }
            }

            if (state.isGenerating) {
                item(key = "working") {
                    Text(stringResource(R.string.generator_working), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when (val result = state.result) {
                is GenerationResult.TooFewExercises -> item(key = "too_few") {
                    FitBuddyCard(Modifier.testTag("gen_too_few")) {
                        Text(
                            stringResource(R.string.generator_too_few, result.compatible, result.required),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                is GenerationResult.Success -> {
                    val plan = result.plan
                    val locationName = state.locations.find { it.id == form.locationId }?.name
                        ?: resources.getString(R.string.generator_bodyweight_only)
                    item(key = "why") { WhyCard(plan, locationName) }
                    if (plan.warnings.isNotEmpty()) item(key = "warnings") { WarningsCard(plan.warnings) }
                    itemsIndexed(plan.days, key = { index, _ -> "day_$index" }) { index, day ->
                        FitBuddyCard(Modifier.testTag("gen_day_$index")) {
                            SectionTitle(day.name)
                            Text(
                                pluralStringResource(
                                    R.plurals.generator_day_summary,
                                    day.exercises.size,
                                    day.exercises.size,
                                    WorkoutDuration.estimateMinutes(day.exercises.map { it.targets }),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            day.exercises.forEach { planned ->
                                val exercise = state.exercises[planned.exerciseId]
                                HorizontalDivider(Modifier.padding(vertical = Spacing.xs), color = MaterialTheme.colorScheme.outlineVariant)
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("gen_exercise_${planned.exerciseId}")) {
                                    if (exercise != null) ExerciseThumbnail(exercise, Modifier.padding(end = Spacing.md).size(56.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(exercise?.name ?: planned.exerciseId, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            targetsText(planned.targets, WeightUnit.KG),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (exercise != null) {
                                            Text(
                                                muscleList(exercise.primaryMuscles),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.exclude(planned.exerciseId) },
                                        enabled = !state.isGenerating,
                                        modifier = Modifier.testTag("gen_exclude_${planned.exerciseId}"),
                                    ) {
                                        Icon(
                                            painterResource(R.drawable.ic_close),
                                            contentDescription = stringResource(R.string.generator_exclude, exercise?.name ?: planned.exerciseId),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item(key = "schedule") {
                        FitBuddyCard {
                            SectionTitle(stringResource(R.string.generator_schedule))
                            plan.schedule.toSortedMap().forEach { (weekday, dayIndex) ->
                                Text(
                                    "${weekday.getDisplayName(TextStyle.FULL, Locale.getDefault())} · ${plan.days[dayIndex].name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Spacer(Modifier.height(Spacing.sm))
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = TouchTarget.minimum)
                                    .toggleable(value = state.applySchedule, role = Role.Checkbox, onValueChange = viewModel::setApplySchedule)
                                    .testTag("gen_apply_schedule"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = state.applySchedule, onCheckedChange = null)
                                Text(
                                    stringResource(
                                        if (state.hasSchedule) R.string.generator_apply_schedule_replace else R.string.generator_apply_schedule,
                                    ),
                                    modifier = Modifier.padding(start = Spacing.sm),
                                )
                            }
                        }
                    }
                    if (state.excludedIds.isNotEmpty()) {
                        item(key = "excluded") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    pluralStringResource(R.plurals.generator_excluded, state.excludedIds.size, state.excludedIds.size),
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = viewModel::clearExcluded, modifier = Modifier.testTag("gen_clear_excluded")) {
                                    Text(stringResource(R.string.generator_clear_excluded))
                                }
                            }
                        }
                    }
                    item(key = "actions") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            SecondaryButton(
                                onClick = viewModel::anotherVariation,
                                enabled = !state.isGenerating && !state.isSaving,
                                modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("gen_variation"),
                            ) { Text(stringResource(R.string.generator_regenerate)) }
                            PrimaryButton(
                                onClick = {
                                    val name = resources.getString(R.string.generator_plan_name, resources.getString(form.goal.labelRes()))
                                    viewModel.save(name, onSaved)
                                },
                                enabled = !state.isGenerating && !state.isSaving,
                                modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("gen_save"),
                            ) { Text(stringResource(if (state.isSaving) R.string.generator_saving else R.string.generator_save)) }
                        }
                    }
                }
                null -> Unit
            }
        }
    }
}

private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

@Composable
private fun FormSection(title: String, hint: String? = null, content: @Composable () -> Unit) {
    FitBuddyCard {
        SectionTitle(title)
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.sm))
        content()
    }
}

@Composable
private fun WhyCard(plan: GeneratedPlan, locationName: String) {
    FitBuddyCard(Modifier.testTag("gen_why")) {
        SectionTitle(stringResource(R.string.generator_why))
        plan.notes.forEach { note ->
            Text("• ${note.text(locationName)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Spacing.xs))
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            stringResource(R.string.generator_safety),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WarningsCard(warnings: List<GenerationWarning>) {
    FitBuddyCard(Modifier.testTag("gen_warnings")) {
        SectionTitle(stringResource(R.string.generator_warnings))
        warnings.forEach { warning ->
            Text(
                "• ${warning.text()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

@Composable
private fun lowerMuscles(muscles: Set<MuscleGroup>) = muscleList(muscles).lowercase(Locale.getDefault())

@Composable
private fun GenerationNote.text(locationName: String): String = when (this) {
    is GenerationNote.Structure ->
        pluralStringResource(R.plurals.generator_note_structure, sessionsPerWeek, stringResource(split.labelRes()), sessionsPerWeek)
    is GenerationNote.SessionsCapped -> stringResource(
        if (beginnerLimit) R.string.generator_note_capped_beginner else R.string.generator_note_capped_rest,
        requested,
        used,
    )
    is GenerationNote.EquipmentMatch -> stringResource(R.string.generator_note_equipment, compatible, total, locationName)
    is GenerationNote.AvoidedMovements -> stringResource(
        R.string.generator_note_avoided,
        MovementPattern.entries.filter { it in patterns }.map { stringResource(it.labelRes()) }.joinToString(", "),
    )
    is GenerationNote.ExcludedExercises -> pluralStringResource(R.plurals.generator_note_excluded, count, count)
    GenerationNote.BeginnerFriendly -> stringResource(R.string.generator_note_beginner)
    is GenerationNote.FocusMuscles -> stringResource(R.string.generator_note_focus, lowerMuscles(muscles))
    is GenerationNote.Targets -> stringResource(
        R.string.generator_note_targets,
        stringResource(goal.labelRes()),
        targetsText(main, WeightUnit.KG),
        targetsText(accessory, WeightUnit.KG),
    )
    is GenerationNote.TrimmedForTime -> stringResource(R.string.generator_note_trimmed, sessionMinutes)
    is GenerationNote.RecoveryOrder -> stringResource(R.string.generator_note_recovery, firstDay, lowerMuscles(recovering))
    GenerationNote.NoTargetWeights -> stringResource(R.string.generator_note_no_weights)
}

@Composable
private fun GenerationWarning.text(): String = when (this) {
    is GenerationWarning.MissingMuscles -> stringResource(R.string.generator_warning_missing, lowerMuscles(muscles))
    is GenerationWarning.ShortDay -> pluralStringResource(R.plurals.generator_warning_short, exercises, dayName, exercises)
    is GenerationWarning.OverTime -> stringResource(R.string.generator_warning_over_time, dayName, minutes, available)
    is GenerationWarning.StillRecovering -> stringResource(R.string.generator_warning_recovering, lowerMuscles(muscles))
    is GenerationWarning.Schedule -> when (val schedule = warning) {
        is ScheduleWarning.SameMusclesBackToBack -> stringResource(
            R.string.schedule_warning_back_to_back,
            schedule.first.getDisplayName(TextStyle.FULL, Locale.getDefault()),
            schedule.second.getDisplayName(TextStyle.FULL, Locale.getDefault()),
            lowerMuscles(schedule.muscles),
        )
        is ScheduleWarning.MoreDaysThanAvailable -> stringResource(R.string.schedule_warning_days, schedule.scheduled, schedule.available)
        ScheduleWarning.NoRestDay -> stringResource(R.string.schedule_warning_no_rest)
    }
}
