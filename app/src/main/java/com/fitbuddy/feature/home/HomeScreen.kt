package com.fitbuddy.feature.home

import java.util.Locale
import java.time.format.TextStyle
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import com.fitbuddy.feature.library.MuscleRail
import com.fitbuddy.domain.model.MuscleGroup
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import com.fitbuddy.core.designsystem.component.SupportingText
import com.fitbuddy.core.designsystem.component.StatTile
import com.fitbuddy.core.designsystem.component.SectionHeader
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.core.designsystem.component.PrimaryButton
import com.fitbuddy.core.designsystem.component.SecondaryButton
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ActionCard
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.progress.PeriodSummary
import com.fitbuddy.domain.progress.ProgressMath
import com.fitbuddy.domain.repository.HistoryRepository
import com.fitbuddy.domain.repository.UserProfileRepository
import com.fitbuddy.domain.repository.WorkoutPlanRepository
import com.fitbuddy.domain.repository.WorkoutSessionRepository
import com.fitbuddy.feature.progress.Clock
import com.fitbuddy.feature.progress.durationText
import java.time.LocalTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Greeting(@StringRes val textRes: Int) {
    MORNING(R.string.greeting_morning),
    AFTERNOON(R.string.greeting_afternoon),
    EVENING(R.string.greeting_evening),
}

fun greetingFor(time: LocalTime): Greeting = when (time.hour) {
    in 5..11 -> Greeting.MORNING
    in 12..16 -> Greeting.AFTERNOON
    else -> Greeting.EVENING
}

data class TodayWorkout(val dayId: Long, val planName: String, val dayName: String)

data class HomeUiState(
    val name: String? = null,
    val thisWeek: PeriodSummary = PeriodSummary.EMPTY,
    val lastWeekWorkouts: Int = 0,
    val activeSessionId: Long? = null,
    val today: TodayWorkout? = null,
    val hasSchedule: Boolean = false,
    /** Monday to Sunday of this week, and which of them had a workout. */
    val week: List<WeekDay> = emptyList(),
)

data class WeekDay(val date: LocalDate, val worked: Boolean, val isToday: Boolean)

internal fun weekOf(today: LocalDate, workoutDays: Set<LocalDate>): List<WeekDay> {
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    return (0L..6L).map { monday.plusDays(it) }.map { WeekDay(it, it in workoutDays, it == today) }
}

class HomeViewModel(
    profileRepository: UserProfileRepository,
    planRepository: WorkoutPlanRepository,
    private val sessionRepository: WorkoutSessionRepository,
    historyRepository: HistoryRepository,
    private val clock: Clock = Clock(),
) : ViewModel() {

    private val plansAndSchedule = combine(planRepository.observePlans(), planRepository.observeSchedule(), ::Pair)

    val uiState: StateFlow<HomeUiState> = combine(
        profileRepository.observeProfile(),
        plansAndSchedule,
        sessionRepository.observeActiveSession(),
        historyRepository.observeCompletedSessions(),
    ) { profile, (plans, schedule), active, sessions ->
        val date = clock.today()
        val todayDayId = schedule[date.dayOfWeek]
        val today = todayDayId?.let { id ->
            plans.firstNotNullOfOrNull { plan -> plan.days.find { it.id == id }?.let { TodayWorkout(id, plan.name, it.name) } }
        }
        HomeUiState(
            name = profile?.displayName,
            thisWeek = ProgressMath.week(sessions, date, clock.zone()),
            lastWeekWorkouts = ProgressMath.week(sessions, date, clock.zone(), weeksAgo = 1).workouts,
            activeSessionId = active?.id,
            today = today,
            hasSchedule = schedule.isNotEmpty(),
            week = weekOf(date, sessions.mapTo(mutableSetOf()) { ProgressMath.date(it.startedAt, clock.zone()) }),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private var starting = false

    /** Both return the running workout instead if there is one, so a second tap cannot start two. */
    fun startToday(onStarted: (Long) -> Unit) = start(onStarted) { sessionRepository.startFromDay(it) }

    fun quickStart(onStarted: (Long) -> Unit) = start(onStarted) { sessionRepository.startEmpty() }

    private fun start(onStarted: (Long) -> Unit, block: suspend (dayId: Long) -> Long) {
        val dayId = uiState.value.today?.dayId ?: -1
        if (starting) return
        starting = true
        viewModelScope.launch {
            try {
                onStarted(block(dayId))
            } finally {
                starting = false
            }
        }
    }

    companion object {
        fun factory(
            profileRepository: UserProfileRepository,
            planRepository: WorkoutPlanRepository,
            sessionRepository: WorkoutSessionRepository,
            historyRepository: HistoryRepository,
        ) = viewModelFactory { initializer { HomeViewModel(profileRepository, planRepository, sessionRepository, historyRepository) } }
    }
}

@Composable
fun HomeScreen(
    onOpenLibrary: () -> Unit,
    onOpenMuscle: (MuscleGroup) -> Unit,
    onOpenMuscleMap: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenProgress: () -> Unit,
) {
    val container = appContainer()
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(
            container.userProfileRepository, container.workoutPlanRepository, container.workoutSessionRepository, container.historyRepository,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeContent(
        state = state,
        onOpenLibrary = onOpenLibrary,
        onOpenMuscle = onOpenMuscle,
        onOpenMuscleMap = onOpenMuscleMap,
        onOpenPlans = onOpenPlans,
        onResume = { state.activeSessionId?.let(onOpenWorkout) },
        onStartToday = { viewModel.startToday(onOpenWorkout) },
        onQuickStart = { viewModel.quickStart(onOpenWorkout) },
        onOpenProgress = onOpenProgress,
    )
}

private val todayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM")

@Composable
private fun HomeContent(
    state: HomeUiState,
    onOpenLibrary: () -> Unit,
    onOpenMuscle: (MuscleGroup) -> Unit,
    onOpenMuscleMap: () -> Unit,
    onOpenPlans: () -> Unit,
    onResume: () -> Unit,
    onStartToday: () -> Unit,
    onQuickStart: () -> Unit,
    onOpenProgress: () -> Unit,
) {
    val greeting = stringResource(remember { greetingFor(LocalTime.now()) }.textRes)
    FitBuddyScreen(
        title = if (state.name == null) greeting else stringResource(R.string.greeting_with_name, greeting, state.name),
        subtitle = remember { LocalDate.now().format(todayFormat) },
        testTag = "screen_home",
    ) {
        item(key = "today") { TodayCard(state, onResume, onStartToday, onQuickStart, onOpenPlans) }
        item(key = "weekly") { WeekCard(state, onOpenProgress) }
        item(key = "library") {
            ActionCard(
                title = stringResource(R.string.home_library_title),
                description = stringResource(R.string.home_library_description),
                actionLabel = stringResource(R.string.library_open),
                icon = R.drawable.ic_search,
                onClick = onOpenLibrary,
                modifier = Modifier.testTag("home_library"),
            )
        }
        muscleSection(onOpenMuscle, onOpenMuscleMap)
    }
}

/** "Train a muscle" with its row of pictures: the same on Home and Workouts. */
internal fun LazyListScope.muscleSection(onOpenMuscle: (MuscleGroup) -> Unit, onOpenMuscleMap: () -> Unit) {
    item(key = "muscles") {
        Column {
            SectionHeader(
                stringResource(R.string.muscles_section),
                action = stringResource(R.string.muscles_open_map),
                actionTag = "open_muscle_map",
                onAction = onOpenMuscleMap,
            )
            // Out to the edges of the screen, so it is clear that the row goes on.
            MuscleRail(
                onOpenMuscle,
                Modifier.layout { measurable, constraints ->
                    val gutter = Spacing.screenGutter.roundToPx()
                    val wide = constraints.maxWidth + gutter * 2
                    val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(-gutter, 0) }
                },
                PaddingValues(horizontal = Spacing.screenGutter),
            )
        }
    }
}

/** The one thing to do now, as the biggest thing on the page. */
@Composable
private fun TodayCard(state: HomeUiState, onResume: () -> Unit, onStartToday: () -> Unit, onQuickStart: () -> Unit, onOpenPlans: () -> Unit) {
    val today = state.today
    val (label, title, detail) = when {
        state.activeSessionId != null -> Triple(R.string.home_now, stringResource(R.string.home_resume_title), stringResource(R.string.home_resume_detail))
        today != null -> Triple(R.string.home_today_title, today.dayName, today.planName)
        state.hasSchedule -> Triple(R.string.home_today_title, stringResource(R.string.home_rest_title), stringResource(R.string.home_today_rest))
        else -> Triple(R.string.home_today_title, stringResource(R.string.home_free_title), stringResource(R.string.home_today_none))
    }
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surface)), shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(20.dp)
            .testTag("home_today"),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(Spacing.xs))
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        SupportingText(detail)
        Spacer(Modifier.height(Spacing.lg))
        val wide = Modifier.fillMaxWidth()
        when {
            state.activeSessionId != null ->
                PrimaryButton(onResume, wide.heightIn(min = TouchTarget.workoutControl).testTag("home_resume"), icon = R.drawable.ic_play) {
                    Text(stringResource(R.string.home_resume_action), style = MaterialTheme.typography.titleMedium)
                }
            today != null -> {
                PrimaryButton(onStartToday, wide.heightIn(min = TouchTarget.workoutControl).testTag("home_start_today"), icon = R.drawable.ic_play) {
                    Text(stringResource(R.string.home_start_today), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(Spacing.sm))
                SecondaryButton(onQuickStart, wide.testTag("home_quick_start"), icon = R.drawable.ic_bolt) { Text(stringResource(R.string.home_quick_start)) }
            }
            else -> {
                PrimaryButton(onQuickStart, wide.testTag("home_quick_start"), icon = R.drawable.ic_bolt) { Text(stringResource(R.string.home_quick_start)) }
                if (!state.hasSchedule) {
                    Spacer(Modifier.height(Spacing.sm))
                    SecondaryButton(onOpenPlans, wide.testTag("home_plan_week"), icon = R.drawable.ic_nav_plans) { Text(stringResource(R.string.home_plan_week)) }
                }
            }
        }
    }
}

@Composable
private fun WeekCard(state: HomeUiState, onOpenProgress: () -> Unit) {
    val week = state.thisWeek
    FitBuddyCard(Modifier.testTag("home_week"), onClick = onOpenProgress, onClickLabel = stringResource(R.string.nav_progress)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.home_weekly_title), Modifier.weight(1f))
            Text(
                stringResource(
                    R.string.progress_vs_last_week,
                    pluralStringResource(R.plurals.progress_workouts, state.lastWeekWorkouts, state.lastWeekWorkouts),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.lg), horizontalArrangement = Arrangement.SpaceBetween) {
            state.week.forEach { DayDot(it) }
        }
        if (week.workouts == 0) {
            SupportingText(stringResource(R.string.home_week_none))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StatTile(week.workouts.toString(), stringResource(R.string.stat_workouts))
                StatTile(week.sets.toString(), stringResource(R.string.stat_sets))
                StatTile(durationText(week.durationMillis), stringResource(R.string.stat_time))
            }
        }
    }
}

@Composable
private fun DayDot(day: WeekDay) {
    val name = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val description = if (day.worked) stringResource(R.string.home_day_done, name) else name
    Column(
        Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium,
            color = if (day.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            Modifier
                .size(36.dp)
                .background(if (day.worked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .then(if (day.isToday && !day.worked) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (day.worked) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
            } else {
                Text(day.date.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Preview
@Composable
private fun HomeScreenPreview() {
    FitBuddyTheme {
        HomeContent(
            state = HomeUiState(name = "Alex", today = TodayWorkout(1, "Strength", "Push"), week = weekOf(LocalDate.now(), setOf(LocalDate.now().minusDays(1)))),
            onOpenLibrary = {},
            onOpenMuscle = {},
            onOpenMuscleMap = {},
            onOpenPlans = {},
            onResume = {},
            onStartToday = {},
            onQuickStart = {},
            onOpenProgress = {},
        )
    }
}
