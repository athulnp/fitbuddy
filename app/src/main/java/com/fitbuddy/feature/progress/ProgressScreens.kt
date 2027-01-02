package com.fitbuddy.feature.progress

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import com.fitbuddy.core.designsystem.theme.RecordGold
import com.fitbuddy.core.designsystem.component.StatTile
import com.fitbuddy.core.designsystem.component.SupportingText
import com.fitbuddy.core.designsystem.component.IconBadge
import com.fitbuddy.core.designsystem.component.EmptyState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.core.designsystem.component.SecondaryButton
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.BarChart
import com.fitbuddy.core.designsystem.component.ChartPoint
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.LineChart
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.BodyMapColors
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.WeightConversion
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.progress.ExerciseSession
import com.fitbuddy.domain.progress.Measurement
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.MeasurementUnit
import com.fitbuddy.domain.progress.MuscleWeek
import com.fitbuddy.domain.progress.PeriodSummary
import com.fitbuddy.domain.progress.PersonalRecord
import com.fitbuddy.domain.progress.ProgressMath
import com.fitbuddy.domain.progress.RecordType
import com.fitbuddy.domain.progress.SeriesKind
import com.fitbuddy.domain.progress.SessionStats
import com.fitbuddy.domain.progress.SetPerformance
import com.fitbuddy.feature.library.BodyPair
import com.fitbuddy.feature.library.MuscleNames
import com.fitbuddy.feature.library.labels
import com.fitbuddy.feature.planner.formatWeightNumber
import com.fitbuddy.feature.planner.unitLabel
import com.fitbuddy.feature.planner.weightText
import com.fitbuddy.feature.workout.formatClock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

// ---------------------------------------------------------------- Shared text

private val shortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")
private val longDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val monthTitle: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")

internal fun dateOf(epochMillis: Long): LocalDate = ProgressMath.date(epochMillis, ZoneId.systemDefault())

@Composable
internal fun durationText(millis: Long): String {
    // Round up, so a short workout never reads as "0 min".
    val minutes = ((millis + 59_999) / 60_000).toInt()
    return if (minutes >= 60) stringResource(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
    else stringResource(R.string.duration_minutes, minutes)
}

@Composable
private fun massText(kg: Double, unit: WeightUnit) = "${formatWeightNumber(WeightConversion.fromKg(kg, unit))} ${unitLabel(unit)}"

@Composable
internal fun recordLabel(type: RecordType): String = stringResource(
    when (type) {
        RecordType.HEAVIEST_WEIGHT -> R.string.record_heaviest
        RecordType.BEST_SET_VOLUME -> R.string.record_volume
        RecordType.MOST_REPS -> R.string.record_reps
        RecordType.LONGEST_HOLD -> R.string.record_hold
    },
)

@Composable
internal fun recordValue(record: PersonalRecord, unit: WeightUnit): String = when (record.type) {
    RecordType.HEAVIEST_WEIGHT, RecordType.BEST_SET_VOLUME -> massText(record.value, unit)
    RecordType.MOST_REPS -> pluralStringResource(R.plurals.workout_reps_count, record.value.toInt(), record.value.toInt())
    RecordType.LONGEST_HOLD -> formatClock(record.value.toLong() * 1_000)
}

@Composable
private fun periodLine(summary: PeriodSummary): String = stringResource(
    R.string.progress_week_line,
    pluralStringResource(R.plurals.progress_workouts, summary.workouts, summary.workouts),
    pluralStringResource(R.plurals.progress_sets, summary.sets, summary.sets),
    durationText(summary.durationMillis),
)

@Composable
private fun measurementName(type: MeasurementType): String = stringResource(
    when (type) {
        MeasurementType.BODY_WEIGHT -> R.string.measurement_body_weight
        MeasurementType.BODY_FAT -> R.string.measurement_body_fat
        MeasurementType.WAIST -> R.string.measurement_waist
        MeasurementType.CHEST -> R.string.measurement_chest
        MeasurementType.HIPS -> R.string.measurement_hips
        MeasurementType.ARM -> R.string.measurement_arm
        MeasurementType.THIGH -> R.string.measurement_thigh
    },
)

@Composable
private fun measurementUnitLabel(type: MeasurementType, weightUnit: WeightUnit): String = when (type.unit) {
    MeasurementUnit.KG -> unitLabel(weightUnit)
    MeasurementUnit.PERCENT -> stringResource(R.string.measurement_unit_percent)
    MeasurementUnit.CM -> stringResource(R.string.measurement_unit_cm)
}

/** Body weight follows the weight unit preference; other measurements are shown as stored. */
private fun toDisplay(type: MeasurementType, value: Double, unit: WeightUnit): Double =
    if (type.unit == MeasurementUnit.KG) WeightConversion.fromKg(value, unit) else value

private fun fromDisplay(type: MeasurementType, value: Double, unit: WeightUnit): Double =
    if (type.unit == MeasurementUnit.KG) WeightConversion.toKg(value, unit) else value

@Composable
private fun measurementText(type: MeasurementType, value: Double, unit: WeightUnit): String =
    stringResource(R.string.measurement_value, formatWeightNumber(toDisplay(type, value, unit)), measurementUnitLabel(type, unit))

@Composable
private fun SessionRow(session: SessionStats, unit: WeightUnit, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(vertical = Spacing.sm)
            .testTag("history_session_${session.sessionId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        IconBadge(R.drawable.ic_check, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(session.title ?: stringResource(R.string.progress_untitled_workout), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(
                    R.string.progress_session_line,
                    dateOf(session.startedAt).format(longDate),
                    durationText(session.durationMillis),
                    pluralStringResource(R.plurals.progress_sets, session.completedSets, session.completedSets),
                ) + if (session.volumeKg > 0) " · " + stringResource(R.string.progress_weight_lifted, massText(session.volumeKg, unit)) else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** The body map of this week: what was trained, how much, and what was not. */
@Composable
private fun MuscleWeekCard(week: MuscleWeek, onMuscle: (MuscleGroup) -> Unit) {
    FitBuddyCard(Modifier.testTag("progress_muscles")) {
        SectionTitle(stringResource(R.string.progress_muscles))
        Column(Modifier.padding(top = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            // A full-body exercise lights the whole figure softly, so the muscles trained directly still stand out.
            val direct = week.sets.keys - MuscleGroup.FULL_BODY
            val helping = week.helping + (week.sets.keys - direct)
            // The names below say the same, so the picture is left out for screen readers.
            BodyPair(direct, Modifier.clearAndSetSemantics { }, helping, onMuscle)
            if (week.isEmpty) {
                SupportingText(stringResource(R.string.progress_muscles_none))
            } else {
                MuscleNames(stringResource(R.string.progress_muscles_trained), week.sets.keys, MaterialTheme.colorScheme.primary, onMuscle) { muscle ->
                    val sets = week.sets.getValue(muscle)
                    stringResource(muscle.labelRes()) + " · " + pluralStringResource(R.plurals.progress_sets, sets, sets)
                }
                if (week.helping.isNotEmpty()) MuscleNames(stringResource(R.string.progress_muscles_helped), week.helping, BodyMapColors.helping, onMuscle)
                if (week.missing.isNotEmpty()) {
                    SupportingText(stringResource(R.string.progress_muscles_missing, week.missing.labels()), Modifier.testTag("progress_muscles_missing"))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Progress tab

@Composable
fun ProgressScreen(
    onOpenHistory: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onOpenExercise: (String) -> Unit,
    onOpenMeasurements: () -> Unit,
    onOpenMuscle: (MuscleGroup) -> Unit,
) {
    val container = appContainer()
    val viewModel: ProgressViewModel = viewModel(
        factory = ProgressViewModel.factory(container.historyRepository, container.measurementRepository, container.exerciseRepository, container.userPreferencesRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    FitBuddyScreen(title = stringResource(R.string.nav_progress), subtitle = stringResource(R.string.progress_subtitle), testTag = "screen_progress") {
        if (state.isLoading) return@FitBuddyScreen
        if (!state.hasHistory) {
            item(key = "empty") {
                EmptyState(
                    stringResource(R.string.progress_empty_title),
                    stringResource(R.string.progress_empty),
                    R.drawable.ic_nav_progress,
                    Modifier.testTag("progress_empty"),
                )
            }
        }
        item(key = "week") {
            FitBuddyCard(Modifier.testTag("progress_week")) {
                SectionTitle(stringResource(R.string.progress_this_week))
                val line = periodLine(state.thisWeek)
                Row(
                    // Read out as one sentence instead of six loose words.
                    Modifier.padding(vertical = Spacing.md).testTag("progress_week_line").clearAndSetSemantics { text = AnnotatedString(line) },
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    StatTile(state.thisWeek.workouts.toString(), stringResource(R.string.stat_workouts))
                    StatTile(state.thisWeek.sets.toString(), stringResource(R.string.stat_sets))
                    StatTile(durationText(state.thisWeek.durationMillis), stringResource(R.string.stat_time))
                }
                if (state.thisWeek.volumeKg > 0) {
                    Text(
                        stringResource(R.string.progress_weight_lifted, massText(state.thisWeek.volumeKg, state.weightUnit)),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Text(
                    stringResource(R.string.progress_vs_last_week, pluralStringResource(R.plurals.progress_workouts, state.lastWeek.workouts, state.lastWeek.workouts)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.hasHistory) item(key = "muscles") { MuscleWeekCard(state.muscles, onOpenMuscle) }
        if (state.hasHistory) item(key = "activity") {
            FitBuddyCard {
                SectionTitle(stringResource(R.string.progress_activity))
                val total = state.weeks.sumOf { it.workouts }
                val labels = state.weeks.map { it.weekStart.format(shortDate) }
                BarChart(
                    bars = state.weeks.mapIndexed { i, week -> ChartPoint(i.toFloat(), week.workouts.toFloat(), labels[i]) },
                    valueText = { value -> value.toInt().toString() },
                    summary = stringResource(R.string.progress_activity_summary, pluralStringResource(R.plurals.progress_workouts, total, total)),
                    testTag = "progress_activity",
                )
            }
        }
        item(key = "calendar") {
            CalendarCard(
                month = state.month,
                today = state.today,
                workoutDays = state.workoutDays,
                selected = state.selectedDay,
                summary = state.monthSummary,
                onMonth = viewModel::showMonth,
                onDay = viewModel::selectDay,
            )
        }
        state.selectedDay?.let { day ->
            item(key = "day_sessions") {
                FitBuddyCard(Modifier.testTag("progress_day")) {
                    if (state.selectedDaySessions.isEmpty()) {
                        Text(stringResource(R.string.progress_day_none, day.format(longDate)))
                    }
                    state.selectedDaySessions.forEach { SessionRow(it, state.weightUnit) { onOpenSession(it.sessionId) } }
                }
            }
        }
        if (state.hasHistory) item(key = "records") {
            FitBuddyCard(Modifier.testTag("progress_records")) {
                SectionTitle(stringResource(R.string.progress_records))
                if (state.records.isEmpty()) {
                    Text(stringResource(R.string.progress_records_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.records.forEach { record ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onOpenExercise(record.exerciseId) }
                            .heightIn(min = 60.dp)
                            .testTag("record_${record.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        IconBadge(R.drawable.ic_trophy, size = 40.dp, container = RecordGold.copy(alpha = 0.16f), tint = RecordGold)
                        Column(Modifier.weight(1f)) {
                            Text(record.exerciseName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                recordLabel(record.type) + " · " + dateOf(record.achievedAt).format(shortDate),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(recordValue(record, state.weightUnit), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        item(key = "body_weight") {
            FitBuddyCard(Modifier.testTag("progress_body_weight")) {
                SectionTitle(stringResource(R.string.progress_body_weight))
                val entries = state.bodyWeight
                val latest = entries.lastOrNull()
                if (latest == null) {
                    SupportingText(stringResource(R.string.progress_body_weight_none))
                    Spacer(Modifier.height(Spacing.md))
                } else {
                    val weightLabel = unitLabel(state.weightUnit)
                    LineChart(
                        points = entries.map { ChartPoint(dateOf(it.measuredAt).toEpochDay().toFloat(), toDisplay(it.type, it.value, state.weightUnit).toFloat(), dateOf(it.measuredAt).format(shortDate)) },
                        valueText = { "${formatWeightNumber(it.toDouble())} $weightLabel" },
                        summary = stringResource(
                            R.string.progress_body_weight_summary,
                            measurementText(MeasurementType.BODY_WEIGHT, latest.value, state.weightUnit),
                            dateOf(latest.measuredAt).format(shortDate),
                        ),
                        testTag = "progress_weight_chart",
                    )
                }
                SecondaryButton(
                    onClick = onOpenMeasurements,
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("progress_measurements"),
                ) { Text(stringResource(R.string.progress_measurements)) }
            }
        }
        if (state.recentSessions.isNotEmpty()) {
            item(key = "recent") {
                FitBuddyCard(Modifier.testTag("progress_recent")) {
                    SectionTitle(stringResource(R.string.progress_recent))
                    state.recentSessions.forEachIndexed { index, session ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SessionRow(session, state.weightUnit) { onOpenSession(session.sessionId) }
                    }
                    TextButton(onClick = onOpenHistory, modifier = Modifier.testTag("progress_all_history")) {
                        Text(stringResource(R.string.progress_all_history))
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarCard(
    month: YearMonth,
    today: LocalDate,
    workoutDays: Set<LocalDate>,
    selected: LocalDate?,
    summary: PeriodSummary,
    onMonth: (Long) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    FitBuddyCard(Modifier.testTag("progress_calendar")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonth(-1) }, modifier = Modifier.testTag("calendar_previous")) {
                Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.progress_previous_month))
            }
            Text(
                month.format(monthTitle),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).testTag("calendar_month"),
            )
            IconButton(onClick = { onMonth(1) }, modifier = Modifier.testTag("calendar_next")) {
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.progress_next_month))
            }
        }
        Text(
            stringResource(
                R.string.progress_month_summary,
                pluralStringResource(R.plurals.progress_workouts, summary.workouts, summary.workouts),
                pluralStringResource(R.plurals.progress_sets, summary.sets, summary.sets),
                durationText(summary.durationMillis),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { day ->
                Text(
                    day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val leading = month.atDay(1).dayOfWeek.value - 1
        val cells = List(leading) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                (0 until 7).forEach { i ->
                    val date = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (date != null) DayCell(date, date in workoutDays, date == today, date == selected) { onDay(date) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, worked: Boolean, today: Boolean, selected: Boolean, onClick: () -> Unit) {
    val description = date.format(longDate) + if (worked) ", " + pluralStringResource(R.plurals.progress_workouts, 1, 1) else ""
    Box(
        Modifier
            .fillMaxSize()
            .then(if (worked) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                else if (today) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape) else Modifier,
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("day_${date}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = if (worked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ---------------------------------------------------------------- All workouts

@Composable
fun HistoryListScreen(onBack: () -> Unit, onOpenSession: (Long) -> Unit) {
    val container = appContainer()
    val viewModel: HistoryListViewModel = viewModel(factory = HistoryListViewModel.factory(container.historyRepository))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val unit by container.userPreferencesRepository.preferences.collectAsStateWithLifecycle(UserPreferences())

    Column(Modifier.fillMaxSize().testTag("screen_history")) {
        FitBuddyTopBar(title = stringResource(R.string.history_title), onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md)) {
            if (!state.isLoading && state.months.isEmpty()) {
                item { Text(stringResource(R.string.progress_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            state.months.forEach { (month, sessions) ->
                item(key = "month_$month") {
                    SectionTitle(month.format(monthTitle), Modifier.padding(top = Spacing.md))
                }
                items(sessions, key = { it.sessionId }) { session ->
                    SessionRow(session, unit.weightUnit) { onOpenSession(session.sessionId) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- One exercise

@Composable
fun ExerciseHistoryScreen(exerciseId: String, onBack: () -> Unit, onOpenSession: (Long) -> Unit) {
    val container = appContainer()
    val viewModel: ExerciseHistoryViewModel = viewModel(
        key = "exercise_history_$exerciseId",
        factory = ExerciseHistoryViewModel.factory(exerciseId, container.historyRepository, container.exerciseRepository, container.userPreferencesRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().testTag("screen_exercise_history")) {
        FitBuddyTopBar(title = stringResource(R.string.history_exercise_title), onBack = onBack)
        if (state.isLoading) return@Column
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "name") { Text(state.name.orEmpty(), style = MaterialTheme.typography.headlineSmall) }
            val series = state.series
            if (series == null || series.points.isEmpty()) {
                item(key = "none") { Text(stringResource(R.string.history_exercise_none), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                return@LazyColumn
            }
            item(key = "chart") {
                FitBuddyCard {
                    SectionTitle(
                        stringResource(
                            when (series.kind) {
                                SeriesKind.WEIGHT_KG -> R.string.history_chart_weight
                                SeriesKind.REPS -> R.string.history_chart_reps
                                SeriesKind.SECONDS -> R.string.history_chart_seconds
                            },
                        ),
                    )
                    val unit = state.weightUnit
                    val format: (Double) -> String = when (series.kind) {
                        SeriesKind.WEIGHT_KG -> { kg -> "${formatWeightNumber(WeightConversion.fromKg(kg, unit))}" }
                        SeriesKind.REPS -> { reps -> reps.toInt().toString() }
                        SeriesKind.SECONDS -> { seconds -> formatClock(seconds.toLong() * 1_000) }
                    }
                    val suffix = if (series.kind == SeriesKind.WEIGHT_KG) " " + unitLabel(unit) else ""
                    LineChart(
                        points = series.points.map { ChartPoint(it.date.toEpochDay().toFloat(), it.value.toFloat(), it.date.format(shortDate)) },
                        valueText = { format(it.toDouble()) + suffix },
                        summary = stringResource(
                            R.string.history_chart_summary,
                            series.points.size,
                            series.points.first().date.format(shortDate),
                            series.points.last().date.format(shortDate),
                        ),
                        testTag = "exercise_chart",
                    )
                    state.change?.let { change ->
                        Text(
                            when {
                                abs(change) < 1e-6 -> stringResource(R.string.history_change_same)
                                change > 0 -> stringResource(R.string.history_change_up, format(change) + suffix)
                                else -> stringResource(R.string.history_change_down, format(-change) + suffix)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.testTag("exercise_change"),
                        )
                    }
                }
            }
            if (state.records.isNotEmpty()) {
                item(key = "records") {
                    FitBuddyCard {
                        SectionTitle(stringResource(R.string.progress_records))
                        state.records.forEach { record ->
                            Text(
                                stringResource(R.string.record_line, recordLabel(record.type), recordValue(record, state.weightUnit)) +
                                    " · " + dateOf(record.achievedAt).format(shortDate),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            item(key = "sessions_title") { SectionTitle(stringResource(R.string.history_sessions)) }
            items(state.sessions, key = { it.sessionId }) { session ->
                ExerciseSessionRow(session, state.weightUnit) { onOpenSession(session.sessionId) }
            }
        }
    }
}

@Composable
private fun ExerciseSessionRow(session: ExerciseSession, unit: WeightUnit, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.minimum)
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.xs)
            .testTag("exercise_session_${session.sessionId}"),
    ) {
        Text(dateOf(session.startedAt).format(longDate), style = MaterialTheme.typography.titleSmall)
        Text(session.sets.map { setText(it, unit) }.joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun setText(set: SetPerformance, unit: WeightUnit): String {
    val amount = if (set.measure == com.fitbuddy.domain.model.Measure.SECONDS) {
        stringResource(R.string.workout_seconds_count, set.amount)
    } else {
        pluralStringResource(R.plurals.workout_reps_count, set.amount, set.amount)
    }
    val weight = set.weightKg?.takeIf { it > 0 } ?: return amount
    return stringResource(R.string.workout_last_set, weightText(weight, unit), amount)
}

// ---------------------------------------------------------------- Measurements

@Composable
fun MeasurementsScreen(onBack: () -> Unit) {
    val container = appContainer()
    val viewModel: MeasurementsViewModel = viewModel(
        factory = MeasurementsViewModel.factory(container.measurementRepository, container.userPreferencesRepository, MeasurementType.BODY_WEIGHT),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().testTag("screen_measurements")) {
        FitBuddyTopBar(title = stringResource(R.string.progress_measurements), onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "types") {
                ChipGroup(
                    options = MeasurementType.entries,
                    isSelected = { it == state.type },
                    label = { measurementName(it) },
                    onToggle = viewModel::select,
                    testTagPrefix = "measurement_type_",
                )
            }
            item(key = "chart") {
                FitBuddyCard {
                    SectionTitle(measurementName(state.type))
                    val latest = state.entries.lastOrNull()
                    if (latest == null) {
                        Text(stringResource(R.string.measurement_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val unitText = measurementUnitLabel(state.type, state.weightUnit)
                        LineChart(
                            points = state.entries.takeLast(ProgressViewModel.CHART_POINTS).map {
                                ChartPoint(dateOf(it.measuredAt).toEpochDay().toFloat(), toDisplay(it.type, it.value, state.weightUnit).toFloat(), dateOf(it.measuredAt).format(shortDate))
                            },
                            valueText = { "${formatWeightNumber(it.toDouble())} $unitText" },
                            summary = stringResource(R.string.measurement_chart_summary, state.entries.size, measurementText(state.type, latest.value, state.weightUnit)),
                            testTag = "measurement_chart",
                        )
                    }
                    SecondaryButton(
                        onClick = { adding = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("measurement_add"),
                    ) { Text(stringResource(R.string.progress_add_entry)) }
                    Text(stringResource(R.string.measurement_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(state.entries.asReversed(), key = { it.id }) { entry ->
                MeasurementRow(entry, state.weightUnit, onDelete = { viewModel.delete(entry.id) })
            }
        }
    }

    if (adding) {
        AddMeasurementDialog(
            type = state.type,
            weightUnit = state.weightUnit,
            onAdd = { value -> viewModel.add(fromDisplay(state.type, value, state.weightUnit)).also { if (it) adding = false } },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun MeasurementRow(entry: Measurement, unit: WeightUnit, onDelete: () -> Unit) {
    val date = dateOf(entry.measuredAt).format(longDate)
    Row(Modifier.fillMaxWidth().testTag("measurement_${entry.id}"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(measurementText(entry.type, entry.value, unit), style = MaterialTheme.typography.titleSmall)
            Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("measurement_delete_${entry.id}")) {
            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.measurement_delete, date))
        }
    }
}

@Composable
private fun AddMeasurementDialog(type: MeasurementType, weightUnit: WeightUnit, onAdd: (Double) -> Boolean, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val name = measurementName(type)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.measurement_add_title, name.lowercase(Locale.getDefault()))) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { value ->
                        text = value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                        invalid = false
                    },
                    label = { Text(stringResource(R.string.measurement_add_label, measurementUnitLabel(type, weightUnit))) },
                    singleLine = true,
                    isError = invalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("measurement_value"),
                )
                Text(
                    stringResource(if (invalid) R.string.measurement_invalid else R.string.measurement_add_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = text.replace(',', '.').toDoubleOrNull()
                    invalid = value == null || !onAdd(value)
                },
                modifier = Modifier.testTag("measurement_save"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
