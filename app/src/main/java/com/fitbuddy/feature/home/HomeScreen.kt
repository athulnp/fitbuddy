package com.fitbuddy.feature.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
)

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
fun HomeScreen(onOpenLibrary: () -> Unit, onOpenWorkout: (Long) -> Unit, onOpenProgress: () -> Unit) {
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
        onResume = { state.activeSessionId?.let(onOpenWorkout) },
        onStartToday = { viewModel.startToday(onOpenWorkout) },
        onQuickStart = { viewModel.quickStart(onOpenWorkout) },
        onOpenProgress = onOpenProgress,
    )
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    onOpenLibrary: () -> Unit,
    onResume: () -> Unit,
    onStartToday: () -> Unit,
    onQuickStart: () -> Unit,
    onOpenProgress: () -> Unit,
) {
    val greeting = stringResource(remember { greetingFor(LocalTime.now()) }.textRes)
    FitBuddyScreen(
        title = if (state.name == null) greeting else stringResource(R.string.greeting_with_name, greeting, state.name),
        subtitle = stringResource(R.string.tagline),
        testTag = "screen_home",
    ) {
        item(key = "today") {
            FitBuddyCard(Modifier.testTag("home_today")) {
                if (state.activeSessionId != null) {
                    SectionTitle(stringResource(R.string.home_resume_title))
                    Spacer(Modifier.height(Spacing.md))
                    Button(
                        onClick = onResume,
                        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.workoutControl).testTag("home_resume"),
                    ) { Text(stringResource(R.string.home_resume_action)) }
                    return@FitBuddyCard
                }
                SectionTitle(stringResource(R.string.home_today_title))
                val today = state.today
                Text(
                    when {
                        today != null -> stringResource(R.string.home_today_planned, today.planName, today.dayName)
                        state.hasSchedule -> stringResource(R.string.home_today_rest)
                        else -> stringResource(R.string.home_today_none)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.md))
                if (today != null) {
                    Button(
                        onClick = onStartToday,
                        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.workoutControl).testTag("home_start_today"),
                    ) { Text(stringResource(R.string.home_start_today)) }
                    Spacer(Modifier.height(Spacing.sm))
                }
                OutlinedButton(
                    onClick = onQuickStart,
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("home_quick_start"),
                ) { Text(stringResource(R.string.home_quick_start)) }
            }
        }
        item(key = "weekly") {
            val week = state.thisWeek
            ActionCard(
                title = stringResource(R.string.home_weekly_title),
                description = if (week.workouts == 0) {
                    stringResource(R.string.home_week_none)
                } else {
                    stringResource(
                        R.string.progress_week_line,
                        pluralStringResource(R.plurals.progress_workouts, week.workouts, week.workouts),
                        pluralStringResource(R.plurals.progress_sets, week.sets, week.sets),
                        durationText(week.durationMillis),
                    )
                } + "\n" + stringResource(
                    R.string.progress_vs_last_week,
                    pluralStringResource(R.plurals.progress_workouts, state.lastWeekWorkouts, state.lastWeekWorkouts),
                ),
                actionLabel = stringResource(R.string.nav_progress),
                onClick = onOpenProgress,
                modifier = Modifier.testTag("home_week"),
            )
        }
        item(key = "library") {
            ActionCard(
                title = stringResource(R.string.home_library_title),
                description = stringResource(R.string.home_library_description),
                actionLabel = stringResource(R.string.library_open),
                onClick = onOpenLibrary,
                modifier = Modifier.testTag("home_library"),
            )
        }
    }
}

@Preview
@Composable
private fun HomeScreenPreview() {
    FitBuddyTheme {
        HomeContent(
            state = HomeUiState(name = "Alex", today = TodayWorkout(1, "Strength", "Push")),
            onOpenLibrary = {},
            onResume = {},
            onStartToday = {},
            onQuickStart = {},
            onOpenProgress = {},
        )
    }
}
