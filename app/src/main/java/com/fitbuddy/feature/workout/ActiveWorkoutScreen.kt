package com.fitbuddy.feature.workout

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.RowScope
import androidx.annotation.DrawableRes
import com.fitbuddy.feature.library.ExerciseThumbnail
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.core.designsystem.component.PrimaryButton
import com.fitbuddy.core.designsystem.component.SecondaryButton
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SessionExercise
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutSession
import com.fitbuddy.domain.model.WorkoutSet
import com.fitbuddy.domain.session.SessionClock
import com.fitbuddy.domain.session.SessionMath
import com.fitbuddy.feature.library.BuiltInDemo
import com.fitbuddy.feature.library.MuscleMap
import com.fitbuddy.feature.planner.muscleList
import com.fitbuddy.feature.planner.targetsText
import com.fitbuddy.feature.planner.unitLabel
import com.fitbuddy.feature.planner.weightText
import kotlinx.coroutines.delay

private enum class WorkoutDialog { FINISH, DISCARD, NOTES, REPLACE, HOW_TO }

private const val TICK_MILLIS = 500L
private val RPE_OPTIONS = (6..10).toList()

@Composable
fun ActiveWorkoutScreen(
    sessionId: Long,
    onBack: () -> Unit,
    onAddExercise: (locationId: Long?) -> Unit,
    onBrowseReplacement: (sessionExerciseId: Long, locationId: Long?) -> Unit,
    onFinished: () -> Unit,
    onDiscarded: () -> Unit,
) {
    val container = appContainer()
    val viewModel: ActiveWorkoutViewModel = viewModel(
        key = "workout_$sessionId",
        factory = ActiveWorkoutViewModel.factory(
            sessionId,
            container.workoutSessionRepository,
            container.exerciseRepository,
            container.locationRepository,
            container.userPreferencesRepository,
            container.restAlarm,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val now = rememberNow()
    var dialog by rememberSaveable { mutableStateOf<WorkoutDialog?>(null) }

    KeepScreenOn()
    AskForNotificationsOnFirstRest(resting = state.session?.restEndsAt != null)

    Column(Modifier.fillMaxSize().imePadding().testTag("screen_active_workout")) {
        val session = state.session
        if (state.isLoading) return@Column
        if (session == null || !session.state.isActive) {
            FitBuddyTopBar(title = stringResource(R.string.workout_quick_title), onBack = onBack)
            Text(stringResource(R.string.workout_not_found), modifier = Modifier.padding(Spacing.screenGutter))
            return@Column
        }
        WorkoutHeader(
            session = session,
            now = now,
            onBack = onBack,
            onPause = viewModel::pause,
            onResume = viewModel::resume,
            onFinish = { dialog = WorkoutDialog.FINISH },
        )
        ProgressRow(session, state.exerciseIndex)
        if (state.isPaused) PausedBanner(onResume = viewModel::resume)
        RestBanner(session, now, onAdd = viewModel::extendRest, onSkip = viewModel::skipRest)

        LazyColumn(
            modifier = Modifier.weight(1f).testTag("workout_list"),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            val exercise = state.exercise
            if (exercise == null) {
                item(key = "empty") { Text(stringResource(R.string.workout_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                item(key = "exercise_${exercise.id}") {
                    ExerciseCard(
                        state = state,
                        exercise = exercise,
                        onPrevious = { viewModel.showExercise(state.exerciseIndex - 1) },
                        onNext = { viewModel.showExercise(state.exerciseIndex + 1) },
                        onHowTo = { dialog = WorkoutDialog.HOW_TO },
                        onReplace = { dialog = WorkoutDialog.REPLACE },
                        onSkip = viewModel::toggleSkip,
                    )
                }
                item(key = "sets_${exercise.id}") {
                    SetsCard(
                        exercise = exercise,
                        selectedSetId = state.selectedSet?.id,
                        unit = state.weightUnit,
                        onSelect = viewModel::selectSet,
                        onRemove = viewModel::removeSet,
                        onAdd = viewModel::addSet,
                    )
                }
            }
            item(key = "add_exercise") {
                SecondaryButton(
                    onClick = { onAddExercise(session.locationId) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("active_add_exercise"),
                ) { Text(stringResource(R.string.workout_add_exercise)) }
            }
            item(key = "notes") {
                SecondaryButton(
                    onClick = { dialog = WorkoutDialog.NOTES },
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("active_notes"),
                ) {
                    Text(
                        session.notes.ifBlank { stringResource(R.string.workout_notes) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val exercise = state.exercise
        if (exercise != null && !exercise.skipped && !state.isPaused) {
            EntryPanel(state = state, exercise = exercise, viewModel = viewModel)
        }
    }

    val session = state.session ?: return
    when (dialog) {
        WorkoutDialog.FINISH -> FinishDialog(
            completedSets = SessionMath.progress(session).completedSets,
            onFinish = {
                dialog = null
                viewModel.finish(onFinished)
            },
            onDiscard = { dialog = WorkoutDialog.DISCARD },
            onDismiss = { dialog = null },
        )
        WorkoutDialog.DISCARD -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.workout_discard_title)) },
            text = { Text(stringResource(R.string.workout_discard_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialog = null
                        viewModel.cancel(onDiscarded)
                    },
                    modifier = Modifier.testTag("discard_confirm"),
                ) { Text(stringResource(R.string.workout_discard), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.workout_keep_going)) } },
        )
        WorkoutDialog.NOTES -> NotesDialog(
            initial = session.notes,
            onSave = {
                viewModel.saveNotes(it)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        WorkoutDialog.REPLACE -> state.exercise?.let { exercise ->
            ReplaceDialog(
                exerciseName = exercise.exerciseName,
                alternatives = state.alternatives.map { it.id to it.name },
                hasCompletedSets = exercise.sets.any { it.status == SetStatus.COMPLETED },
                onPick = {
                    viewModel.replaceWith(it)
                    dialog = null
                },
                onBrowse = {
                    dialog = null
                    onBrowseReplacement(exercise.id, session.locationId)
                },
                onDismiss = { dialog = null },
            )
        }
        WorkoutDialog.HOW_TO -> state.exercise?.let { exercise ->
            HowToDialog(exercise.exerciseName, state.catalog[exercise.exerciseId], onDismiss = { dialog = null })
        }
        null -> Unit
    }
}

// ---------------------------------------------------------------- Time

/** Wall-clock time that ticks only while the screen is visible. Read it in small composables. */
@Composable
private fun rememberNow(): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now.longValue = System.currentTimeMillis()
                delay(TICK_MILLIS)
            }
        }
    }
    return now
}

internal fun formatClock(millis: Long): String {
    val totalSeconds = (millis + 999) / 1_000
    val hours = totalSeconds / 3_600
    val minutes = totalSeconds % 3_600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** Asked in context, the first time a rest starts; the workout works the same if declined. */
@Composable
private fun AskForNotificationsOnFirstRest(resting: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(resting) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (resting && !asked && !granted) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

// ---------------------------------------------------------------- Header

@Composable
private fun WorkoutHeader(
    session: WorkoutSession,
    now: State<Long>,
    onBack: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.action_back))
        }
        Column(Modifier.weight(1f)) {
            Text(
                session.dayName ?: stringResource(R.string.workout_quick_title),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ElapsedText(session, now)
        }
        if (session.pausedAt == null) {
            IconButton(onClick = onPause, modifier = Modifier.testTag("active_pause")) {
                Icon(painterResource(R.drawable.ic_pause), contentDescription = stringResource(R.string.workout_pause))
            }
        } else {
            IconButton(onClick = onResume, modifier = Modifier.testTag("active_resume")) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = stringResource(R.string.workout_resume))
            }
        }
        SecondaryButton(onClick = onFinish, modifier = Modifier.padding(end = Spacing.sm).testTag("active_finish")) {
            Text(stringResource(R.string.workout_finish))
        }
    }
}

@Composable
private fun ElapsedText(session: WorkoutSession, now: State<Long>) {
    Text(
        formatClock(SessionClock.elapsedMillis(session, now.value)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("active_elapsed"),
    )
}

@Composable
private fun ProgressRow(session: WorkoutSession, exerciseIndex: Int) {
    val progress = SessionMath.progress(session)
    Column(Modifier.padding(horizontal = Spacing.screenGutter)) {
        LinearProgressIndicator(
            progress = { progress.fraction },
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().height(6.dp),
        )
        Text(
            stringResource(
                R.string.workout_progress,
                (exerciseIndex + 1).coerceAtMost(session.exercises.size),
                session.exercises.size,
                progress.completedSets,
                progress.totalSets,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs).testTag("active_progress"),
        )
    }
}

@Composable
private fun PausedBanner(onResume: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(Spacing.screenGutter, Spacing.sm),
    ) {
        Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.workout_paused), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.workout_paused_hint), style = MaterialTheme.typography.bodySmall)
            }
            PrimaryButton(
                onClick = onResume,
                modifier = Modifier.heightIn(min = TouchTarget.workoutControl).testTag("paused_resume"),
            ) { Text(stringResource(R.string.workout_resume)) }
        }
    }
}

@Composable
private fun RestBanner(session: WorkoutSession, now: State<Long>, onAdd: () -> Unit, onSkip: () -> Unit) {
    val remaining = SessionClock.restRemainingMillis(session, now.value)
    val haptics = LocalHapticFeedback.current
    var wasResting by remember(session.restEndsAt) { mutableStateOf(remaining > 0) }
    LaunchedEffect(remaining == 0L) {
        if (remaining == 0L && wasResting) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            wasResting = false
        }
    }
    if (remaining <= 0) return
    val total = (session.restTotalSeconds ?: 0) * 1_000f
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm).testTag("rest_banner"),
    ) {
        Column(Modifier.padding(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.workout_rest), style = MaterialTheme.typography.labelLarge)
                    Text(
                        formatClock(remaining),
                        style = MaterialTheme.typography.displaySmall,
                        modifier = Modifier.testTag("rest_remaining"),
                    )
                }
                SecondaryButton(onClick = onAdd, modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("rest_add")) {
                    Text(stringResource(R.string.workout_rest_add))
                }
                Spacer(Modifier.size(Spacing.sm))
                PrimaryButton(onClick = onSkip, modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("rest_skip")) {
                    Text(stringResource(R.string.workout_rest_skip))
                }
            }
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { (remaining / total).coerceIn(0f, 1f) },
                    trackColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Exercise and sets

@Composable
private fun ExerciseCard(
    state: ActiveWorkoutUiState,
    exercise: SessionExercise,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onHowTo: () -> Unit,
    onReplace: () -> Unit,
    onSkip: () -> Unit,
) {
    val catalogEntry = state.catalog[exercise.exerciseId]
    val count = state.session?.exercises?.size ?: 0
    FitBuddyCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, enabled = state.exerciseIndex > 0, modifier = Modifier.testTag("exercise_prev")) {
                Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.workout_previous_exercise))
            }
            if (catalogEntry != null) ExerciseThumbnail(catalogEntry, Modifier.padding(end = Spacing.md).size(56.dp))
            Column(Modifier.weight(1f)) {
                Text(exercise.exerciseName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("active_exercise_name"))
                if (catalogEntry != null) {
                    Text(
                        muscleList(catalogEntry.primaryMuscles),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onNext, enabled = state.exerciseIndex < count - 1, modifier = Modifier.testTag("exercise_next")) {
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.workout_next_exercise))
            }
        }
        Text(
            stringResource(R.string.workout_target, targetsText(exercise.targets, state.weightUnit)),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = Spacing.sm),
            color = MaterialTheme.colorScheme.primary,
        )
        val last = state.lastPerformance
        Text(
            if (last == null || last.sets.isEmpty()) {
                stringResource(R.string.workout_last_time_none)
            } else {
                stringResource(R.string.workout_last_time, last.sets.map { lastSetText(it, last.measure, state.weightUnit) }.joinToString(", "))
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("active_last_time"),
        )
        if (exercise.skipped) {
            Text(stringResource(R.string.workout_skipped), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ExerciseAction(stringResource(R.string.workout_how_to), R.drawable.ic_play, "active_how_to", onHowTo)
            ExerciseAction(stringResource(R.string.workout_replace), R.drawable.ic_swap, "active_replace", onReplace)
            ExerciseAction(stringResource(if (exercise.skipped) R.string.workout_unskip else R.string.workout_skip), R.drawable.ic_skip, "active_skip", onSkip)
        }
    }
}

/** Icon over label, three across: big enough to hit with a tired hand. */
@Composable
private fun RowScope.ExerciseAction(label: String, @DrawableRes icon: Int, tag: String, onClick: () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = TouchTarget.button)
            .padding(vertical = Spacing.sm)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun amountText(amount: Int, measure: Measure): String = when (measure) {
    Measure.REPS -> pluralStringResource(R.plurals.workout_reps_count, amount, amount)
    Measure.SECONDS -> stringResource(R.string.workout_seconds_count, amount)
}

@Composable
private fun setResultText(set: WorkoutSet, measure: Measure, unit: WeightUnit): String {
    var text = amountText(set.actualReps ?: 0, measure)
    set.actualWeightKg?.let { text = stringResource(R.string.workout_set_weight, text, weightText(it, unit)) }
    set.rpe?.let { text = stringResource(R.string.workout_set_rpe, text, it) }
    return text
}

/** "20 kg × 10", or just "10 reps" / "30 s" without a weight. */
@Composable
private fun lastSetText(set: WorkoutSet, measure: Measure, unit: WeightUnit): String {
    val amount = amountText(set.actualReps ?: 0, measure)
    val weight = set.actualWeightKg ?: return amount
    return stringResource(R.string.workout_last_set, weightText(weight, unit), amount)
}

@Composable
private fun SetsCard(
    exercise: SessionExercise,
    selectedSetId: Long?,
    unit: WeightUnit,
    onSelect: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    FitBuddyCard {
        exercise.sets.forEach { set ->
            val selected = set.id == selectedSetId
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = TouchTarget.button)
                    .clip(MaterialTheme.shapes.small)
                    .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                    .clickable { onSelect(set.id) }
                    .padding(horizontal = Spacing.sm)
                    .testTag("set_row_${set.setNumber}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val done = set.status == SetStatus.COMPLETED
                Text(
                    stringResource(R.string.workout_set_label, set.setNumber),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected || done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = Spacing.md),
                )
                Text(
                    if (done) {
                        setResultText(set, exercise.targets.measure, unit)
                    } else {
                        stringResource(R.string.workout_set_target, com.fitbuddy.feature.planner.amountText(exercise.targets))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (done) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(Spacing.md).testTag("set_done_${set.setNumber}"),
                    )
                } else {
                    IconButton(onClick = { onRemove(set.id) }, modifier = Modifier.testTag("set_remove_${set.setNumber}")) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.workout_set_remove, set.setNumber))
                    }
                }
            }
        }
        TextButton(
            onClick = onAdd,
            modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("active_add_set"),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Text(stringResource(R.string.workout_add_set))
        }
    }
}

// ---------------------------------------------------------------- Set entry (always visible)

@Composable
private fun EntryPanel(state: ActiveWorkoutUiState, exercise: SessionExercise, viewModel: ActiveWorkoutViewModel) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth().testTag("entry_panel"),
    ) {
        Column(Modifier.padding(horizontal = Spacing.screenGutter, vertical = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val set = state.selectedSet
            if (set == null) {
                Text(stringResource(R.string.workout_all_done), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = Spacing.sm))
                return@Column
            }
            Text(
                if (state.isEditingCompletedSet) {
                    stringResource(R.string.workout_editing, set.setNumber)
                } else {
                    stringResource(R.string.workout_recording, set.setNumber, exercise.sets.size)
                },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.testTag("entry_title"),
            )
            val timed = exercise.targets.measure == Measure.SECONDS
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Stepper(
                    label = stringResource(if (timed) R.string.workout_seconds else R.string.workout_reps),
                    value = viewModel.amount,
                    onValueChange = viewModel::onAmountChange,
                    onStep = viewModel::adjustAmount,
                    keyboardType = KeyboardType.Number,
                    tag = "amount",
                    modifier = Modifier.weight(1f),
                )
                val unit = unitLabel(state.weightUnit)
                val bodyweight = state.catalog[exercise.exerciseId]?.isBodyweight == true
                Stepper(
                    label = stringResource(if (bodyweight) R.string.workout_weight_optional else R.string.workout_weight, unit),
                    value = viewModel.weight,
                    onValueChange = viewModel::onWeightChange,
                    onStep = viewModel::adjustWeight,
                    keyboardType = KeyboardType.Decimal,
                    tag = "weight",
                    modifier = Modifier.weight(1f),
                )
            }
            Text(stringResource(R.string.workout_rpe), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChipGroup(
                options = RPE_OPTIONS,
                isSelected = { it == viewModel.rpe },
                label = { it.toString() },
                onToggle = { viewModel.selectRpe(if (viewModel.rpe == it) null else it) },
                testTagPrefix = "rpe_",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.isEditingCompletedSet) {
                    TextButton(onClick = viewModel::reopenSelectedSet, modifier = Modifier.testTag("set_reopen")) {
                        Text(stringResource(R.string.workout_mark_not_done))
                    }
                }
                PrimaryButton(
                    onClick = viewModel::completeSet,
                    enabled = viewModel.entryIsValid(),
                    modifier = Modifier.weight(1f).heightIn(min = TouchTarget.workoutControl).testTag("active_complete"),
                ) {
                    Text(
                        stringResource(if (state.isEditingCompletedSet) R.string.workout_save_set else R.string.workout_complete_set),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun Stepper(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    keyboardType: KeyboardType,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            FilledTonalIconButton(
                onClick = { onStep(-1) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.size(TouchTarget.minimum).testTag("${tag}_minus"),
            ) {
                Text("−", style = MaterialTheme.typography.headlineSmall)
            }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.weight(1f).testTag("${tag}_value"),
            )
            FilledTonalIconButton(
                onClick = { onStep(1) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.size(TouchTarget.minimum).testTag("${tag}_plus"),
            ) {
                Text("+", style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

// ---------------------------------------------------------------- Dialogs

@Composable
private fun FinishDialog(completedSets: Int, onFinish: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_finish_title)) },
        text = {
            Column {
                Text(pluralStringResource(R.plurals.workout_finish_message, completedSets, completedSets))
                TextButton(onClick = onDiscard, modifier = Modifier.testTag("finish_discard")) {
                    Text(stringResource(R.string.workout_discard), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onFinish, modifier = Modifier.testTag("finish_confirm")) { Text(stringResource(R.string.workout_finish_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.workout_keep_going)) } },
    )
}

@Composable
private fun NotesDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_notes)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(1_000) },
                placeholder = { Text(stringResource(R.string.workout_notes_hint)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("notes_field"),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }, modifier = Modifier.testTag("notes_save")) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun ReplaceDialog(
    exerciseName: String,
    alternatives: List<Pair<String, String>>,
    hasCompletedSets: Boolean,
    onPick: (String) -> Unit,
    onBrowse: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_replace_title, exerciseName)) },
        text = {
            LazyColumn {
                item {
                    SectionTitle(stringResource(R.string.workout_replace_alternatives))
                    if (alternatives.isEmpty()) Text(stringResource(R.string.workout_replace_none))
                }
                items(alternatives, key = { it.first }) { (id, name) ->
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.minimum)
                            .clickable { onPick(id) }
                            .padding(vertical = Spacing.md)
                            .testTag("replace_$id"),
                    )
                }
                item {
                    TextButton(onClick = onBrowse, modifier = Modifier.testTag("replace_browse")) { Text(stringResource(R.string.workout_replace_browse)) }
                    if (hasCompletedSets) {
                        Text(stringResource(R.string.workout_replace_note), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun HowToDialog(name: String, exercise: com.fitbuddy.domain.model.Exercise?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (exercise != null) {
                    item {
                        BuiltInDemo(exercise.id, name, exercise.movementPattern)
                    }
                    item { MuscleMap(exercise.primaryMuscles, exercise.secondaryMuscles, Modifier.fillMaxWidth().height(160.dp)) }
                    items(exercise.instructions.withIndex().toList(), key = { "step_${it.index}" }) { (index, step) ->
                        Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium)
                    }
                    items(exercise.safetyNotes, key = { "safety_$it" }) { note ->
                        Text("• $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("how_to_close")) { Text(stringResource(R.string.action_close)) } },
    )
}
