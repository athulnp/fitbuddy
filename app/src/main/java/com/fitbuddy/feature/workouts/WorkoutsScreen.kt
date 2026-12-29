package com.fitbuddy.feature.workouts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ActionCard
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.feature.planner.WorkoutsViewModel

@Composable
fun WorkoutsScreen(onOpenLibrary: () -> Unit, onOpenPlan: (Long) -> Unit, onImport: (String) -> Unit) {
    val container = appContainer()
    val viewModel: WorkoutsViewModel = viewModel(
        factory = WorkoutsViewModel.factory(container.workoutPlanRepository, container.locationRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showNewPlan by rememberSaveable { mutableStateOf(false) }
    // Chat apps often label .json attachments as plain text or binary, so accept those too.
    val openShared = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImport(uri.toString())
    }

    FitBuddyScreen(
        title = stringResource(R.string.nav_workouts),
        subtitle = stringResource(R.string.workouts_subtitle),
        testTag = "screen_workouts",
    ) {
        item(key = "plans_title") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SectionTitle(stringResource(R.string.plans_list_title))
                Button(
                    onClick = { showNewPlan = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("plan_new"),
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Text(stringResource(R.string.plan_new))
                }
                OutlinedButton(
                    onClick = { openShared.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("plan_import"),
                ) { Text(stringResource(R.string.workouts_import)) }
            }
        }
        if (!state.isLoading && state.plans.isEmpty()) {
            item(key = "plans_empty") {
                Text(stringResource(R.string.plans_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(state.plans, key = { "plan_${it.id}" }) { plan ->
            val location = state.locations.find { it.id == plan.locationId }?.name
            FitBuddyCard(Modifier.clickable { onOpenPlan(plan.id) }.testTag("plan_row_${plan.name}")) {
                Text(plan.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = listOfNotNull(
                        stringResource(plan.splitType.labelRes()),
                        pluralStringResource(R.plurals.plan_day_count, plan.days.size, plan.days.size),
                        location,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "library") {
            ActionCard(
                title = stringResource(R.string.home_library_title),
                description = stringResource(R.string.home_library_description),
                actionLabel = stringResource(R.string.library_open),
                onClick = onOpenLibrary,
                modifier = Modifier.testTag("workouts_library"),
            )
        }
    }

    if (showNewPlan) {
        NewPlanDialog(
            locations = state.locations,
            onDismiss = { showNewPlan = false },
            onCreate = { name, split, locationId ->
                showNewPlan = false
                viewModel.createPlan(name, split, locationId, onOpenPlan)
            },
        )
    }
}

@Composable
private fun NewPlanDialog(
    locations: List<WorkoutLocation>,
    onDismiss: () -> Unit,
    onCreate: (String, SplitType, Long?) -> Unit,
) {
    val defaultName = stringResource(R.string.plan_name_default)
    var name by rememberSaveable { mutableStateOf(defaultName) }
    var split by rememberSaveable { mutableStateOf(SplitType.FULL_BODY) }
    // Default to the only location when there is just one.
    var locationId by rememberSaveable { mutableStateOf(locations.singleOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.plan_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(WorkoutRules.MAX_PLAN_NAME) },
                    label = { Text(stringResource(R.string.plan_name)) },
                    singleLine = true,
                    isError = name.isBlank(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("new_plan_name"),
                )
                Text(stringResource(R.string.plan_split), style = MaterialTheme.typography.titleSmall)
                ChipGroup(
                    options = SplitType.entries,
                    isSelected = { it == split },
                    label = { stringResource(it.labelRes()) },
                    onToggle = { split = it },
                    testTagPrefix = "new_plan_split_",
                )
                if (locations.isNotEmpty()) {
                    Text(stringResource(R.string.plan_location), style = MaterialTheme.typography.titleSmall)
                    ChipGroup(
                        options = listOf<Long?>(null) + locations.map { it.id },
                        isSelected = { it == locationId },
                        label = { id -> locations.find { it.id == id }?.name ?: stringResource(R.string.plan_location_any) },
                        onToggle = { locationId = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name, split, locationId) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("new_plan_create"),
            ) { Text(stringResource(R.string.plan_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
