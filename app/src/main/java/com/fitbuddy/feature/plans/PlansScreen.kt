package com.fitbuddy.feature.plans

import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import com.fitbuddy.core.designsystem.component.SupportingText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ActionCard
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.planner.ScheduleWarning
import com.fitbuddy.feature.planner.ScheduleOption
import com.fitbuddy.feature.planner.ScheduleViewModel
import com.fitbuddy.feature.planner.muscleList
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun PlansScreen(onOpenGenerator: () -> Unit) {
    val container = appContainer()
    val viewModel: ScheduleViewModel = viewModel(
        factory = ScheduleViewModel.factory(container.workoutPlanRepository, container.exerciseRepository, container.userProfileRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf<DayOfWeek?>(null) }
    val today = remember { LocalDate.now().dayOfWeek }

    FitBuddyScreen(
        title = stringResource(R.string.nav_plans),
        subtitle = stringResource(R.string.plans_subtitle),
        testTag = "screen_plans",
    ) {
        // Without a plan there is nothing to schedule yet, so making one comes first.
        val generator: LazyListScope.() -> Unit = {
            item(key = "generator") {
                ActionCard(
                    title = stringResource(R.string.plans_generator_title),
                    description = stringResource(R.string.generator_card_description),
                    actionLabel = stringResource(R.string.generator_open),
                    icon = R.drawable.ic_sparkle,
                    onClick = onOpenGenerator,
                    modifier = Modifier.testTag("plans_generator"),
                )
            }
        }
        if (state.options.isEmpty()) generator()
        item(key = "schedule") {
            FitBuddyCard {
                SectionTitle(stringResource(R.string.plans_schedule_title))
                SupportingText(stringResource(if (state.options.isEmpty()) R.string.schedule_no_days else R.string.schedule_subtitle))
                Spacer(Modifier.height(Spacing.sm))
                DayOfWeek.entries.forEach { weekday ->
                    WeekdayRow(weekday, state.assignments[weekday], weekday == today, enabled = state.options.isNotEmpty()) { picking = weekday }
                }
            }
        }
        items(state.warnings, key = { it.toString() }) { warning ->
            FitBuddyCard(Modifier.testTag("schedule_warning")) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(warning.text(), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (state.options.isNotEmpty()) generator()
    }

    val weekday = picking
    if (weekday != null) {
        PickWorkoutDialog(
            title = weekday.getDisplayName(TextStyle.FULL, Locale.getDefault()),
            options = state.options,
            selectedId = state.assignments[weekday]?.dayId,
            onPick = {
                viewModel.assign(weekday, it)
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun WeekdayRow(weekday: DayOfWeek, assigned: ScheduleOption?, isToday: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 56.dp)
            .testTag("schedule_${weekday.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            Modifier.size(40.dp).background(if (isToday) colors.primary else colors.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                weekday.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2),
                style = MaterialTheme.typography.labelLarge,
                color = if (isToday) colors.onPrimary else colors.onSurface,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
        Column(Modifier.weight(1f)) {
            val name = weekday.getDisplayName(TextStyle.FULL, Locale.getDefault())
            Text(
                if (isToday) "$name · ${stringResource(R.string.schedule_today)}" else name,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                assigned?.label() ?: stringResource(R.string.schedule_rest),
                style = MaterialTheme.typography.titleSmall,
                color = if (assigned == null) colors.onSurfaceVariant else colors.onSurface,
            )
        }
        if (enabled) {
            Icon(
                painterResource(if (assigned == null) R.drawable.ic_add else R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun ScheduleOption.label() = "$planName · $dayName"

@Composable
private fun ScheduleWarning.text(): String = when (this) {
    is ScheduleWarning.MoreDaysThanAvailable -> stringResource(R.string.schedule_warning_days, scheduled, available)
    is ScheduleWarning.SameMusclesBackToBack -> stringResource(
        R.string.schedule_warning_back_to_back,
        first.getDisplayName(TextStyle.FULL, Locale.getDefault()),
        second.getDisplayName(TextStyle.FULL, Locale.getDefault()),
        muscleList(muscles).lowercase(Locale.getDefault()),
    )
    ScheduleWarning.NoRestDay -> stringResource(R.string.schedule_warning_no_rest)
}

@Composable
private fun PickWorkoutDialog(
    title: String,
    options: List<ScheduleOption>,
    selectedId: Long?,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                item(key = "rest") { OptionRow(stringResource(R.string.schedule_rest), selectedId == null, "pick_rest") { onPick(null) } }
                items(options, key = { it.dayId }) { option ->
                    OptionRow(option.label(), option.dayId == selectedId, "pick_${option.dayName}") { onPick(option.dayId) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun OptionRow(label: String, selected: Boolean, testTag: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.minimum)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = Spacing.sm))
    }
}
