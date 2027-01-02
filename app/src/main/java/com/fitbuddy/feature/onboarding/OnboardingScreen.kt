package com.fitbuddy.feature.onboarding

import com.fitbuddy.feature.library.BodyView
import com.fitbuddy.feature.library.BodySide
import com.fitbuddy.domain.model.MuscleGroup
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.core.designsystem.component.PrimaryButton
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.OptionCard
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.feature.equipment.EquipmentPicker
import com.fitbuddy.feature.profile.form.AvailabilitySection
import com.fitbuddy.feature.profile.form.BasicInfoSection
import com.fitbuddy.feature.profile.form.ExperienceSection
import com.fitbuddy.feature.profile.form.GoalsSection
import com.fitbuddy.feature.profile.form.PreferencesSection
import java.time.Year

@Composable
fun OnboardingScreen() {
    val container = appContainer()
    val locationNames = LocationType.entries.associateWith { stringResource(it.labelRes()) }
    val viewModel: OnboardingViewModel = viewModel(
        factory = OnboardingViewModel.factory(container.setupRepository, container.locationRepository, locationNames),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    OnboardingContent(state = state, actions = viewModel)
}

@Composable
private fun OnboardingContent(state: OnboardingUiState, actions: OnboardingViewModel) {
    BackHandler(enabled = state.step != OnboardingStep.WELCOME) { actions.back() }

    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .testTag("screen_onboarding"),
    ) {
        if (state.step == OnboardingStep.WELCOME) {
            WelcomeStep(isSaving = state.isSaving, onStart = actions::next, onSkipAll = actions::skipAll)
        } else {
            QuestionStep(state, actions)
        }
    }
}

@Composable
private fun WelcomeStep(isSaving: Boolean, onStart: () -> Unit, onSkipAll: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.xxl),
        verticalArrangement = Arrangement.Bottom,
    ) {
        // The body map sets the tone: this is what the app is about.
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = Spacing.xl), contentAlignment = Alignment.Center) {
            BodyView(BodySide.FRONT, setOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.ABS, MuscleGroup.QUADRICEPS, MuscleGroup.BICEPS), Modifier.fillMaxHeight())
        }
        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = stringResource(R.string.onboarding_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xxl))
        PrimaryButton(
            onClick = onStart,
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget.workoutControl)
                .testTag("onboarding_start"),
        ) { Text(stringResource(R.string.onboarding_get_started)) }
        TextButton(
            onClick = onSkipAll,
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget.minimum)
                .testTag("onboarding_skip_all"),
        ) { Text(stringResource(R.string.onboarding_skip_setup)) }
    }
}

@Composable
private fun QuestionStep(state: OnboardingUiState, actions: OnboardingViewModel) {
    val currentYear = Year.now().value
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = Spacing.screenGutter, vertical = Spacing.md)) {
            Text(
                text = stringResource(R.string.onboarding_step_progress, state.step.ordinal, OnboardingStep.QUESTION_COUNT),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.sm))
            LinearProgressIndicator(
                progress = { state.step.ordinal.toFloat() / OnboardingStep.QUESTION_COUNT },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).testTag("onboarding_step_${state.step.name.lowercase()}"),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            item(key = "title_${state.step}") {
                Text(
                    text = stringResource(state.step.titleRes()),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
            }
            item(key = "body_${state.step}") {
                when (state.step) {
                    OnboardingStep.WELCOME -> Unit
                    OnboardingStep.PROFILE ->
                        BasicInfoSection(state.draft, state.errors, currentYear, actions::updateDraft)
                    OnboardingStep.GOALS -> GoalsSection(state.draft, actions::updateDraft)
                    OnboardingStep.EXPERIENCE -> ExperienceSection(state.draft, actions::updateDraft)
                    OnboardingStep.LOCATIONS -> LocationsStep(state, actions)
                    OnboardingStep.EQUIPMENT -> EquipmentStep(state, actions)
                    OnboardingStep.AVAILABILITY ->
                        AvailabilitySection(state.draft, state.errors, currentYear, actions::updateDraft)
                    OnboardingStep.PREFERENCES ->
                        PreferencesSection(state.draft, state.errors, currentYear, actions::updateDraft)
                }
            }
            if (state.saveFailed) {
                item(key = "save_failed") {
                    Text(
                        text = stringResource(R.string.error_save_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        StepControls(
            isLastStep = state.step == OnboardingStep.entries.last(),
            isSaving = state.isSaving,
            onBack = actions::back,
            onSkip = actions::skip,
            onNext = if (state.saveFailed) actions::retrySave else actions::next,
        )
    }
}

@Composable
private fun StepControls(
    isLastStep: Boolean,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        TextButton(
            onClick = onBack,
            enabled = !isSaving,
            modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("onboarding_back"),
        ) { Text(stringResource(R.string.action_back)) }
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = onSkip,
            enabled = !isSaving,
            modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("onboarding_skip"),
        ) { Text(stringResource(R.string.action_skip)) }
        PrimaryButton(
            onClick = onNext,
            enabled = !isSaving,
            modifier = Modifier.heightIn(min = TouchTarget.workoutControl).testTag("onboarding_next"),
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    strokeWidth = Spacing.xs / 2,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.height(Spacing.lg),
                )
            } else {
                Text(stringResource(if (isLastStep) R.string.action_finish else R.string.action_next))
            }
        }
    }
}

@Composable
private fun LocationsStep(state: OnboardingUiState, actions: OnboardingViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = stringResource(R.string.onboarding_locations_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf(LocationType.GYM, LocationType.HOME, LocationType.OUTDOOR).forEach { type ->
            OptionCard(
                title = stringResource(type.labelRes()),
                selected = state.locations.any { it.type == type },
                onClick = { actions.toggleLocationType(type) },
                multiSelect = true,
                modifier = Modifier.testTag("location_$type"),
            )
        }
        state.locations.forEachIndexed { index, location ->
            if (location.type == LocationType.CUSTOM) {
                FitBuddyCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(location.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { actions.removeLocation(index) }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                }
            }
        }
        CustomLocationInput(onAdd = actions::addCustomLocation)
    }
}

@Composable
fun CustomLocationInput(onAdd: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val submit = {
        onAdd(name)
        name = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text(stringResource(R.string.custom_location_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f).testTag("custom_location_name"),
        )
        TextButton(
            onClick = submit,
            enabled = name.isNotBlank(),
            modifier = Modifier.heightIn(min = TouchTarget.minimum),
        ) { Text(stringResource(R.string.action_add)) }
    }
}

@Composable
private fun EquipmentStep(state: OnboardingUiState, actions: OnboardingViewModel) {
    if (state.locations.isEmpty()) {
        Text(
            text = stringResource(R.string.onboarding_equipment_none),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val selectedIndex = state.equipmentLocationIndex.coerceIn(state.locations.indices)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Text(
            text = stringResource(R.string.onboarding_equipment_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.locations.size > 1) {
            ChipGroup(
                options = state.locations.indices.toList(),
                isSelected = { it == selectedIndex },
                label = { state.locations[it].name },
                onToggle = actions::selectEquipmentLocation,
            )
        }
        EquipmentPicker(
            catalog = state.catalog,
            selectedIds = state.locations[selectedIndex].equipmentIds,
            onToggle = actions::toggleEquipment,
        )
    }
}

private fun OnboardingStep.titleRes(): Int = when (this) {
    OnboardingStep.WELCOME -> R.string.onboarding_welcome_title
    OnboardingStep.PROFILE -> R.string.onboarding_profile_title
    OnboardingStep.GOALS -> R.string.onboarding_goals_title
    OnboardingStep.EXPERIENCE -> R.string.onboarding_experience_title
    OnboardingStep.LOCATIONS -> R.string.onboarding_locations_title
    OnboardingStep.EQUIPMENT -> R.string.onboarding_equipment_title
    OnboardingStep.AVAILABILITY -> R.string.onboarding_availability_title
    OnboardingStep.PREFERENCES -> R.string.onboarding_preferences_title
}

@Preview
@Composable
private fun WelcomePreview() {
    FitBuddyTheme { WelcomeStep(isSaving = false, onStart = {}, onSkipAll = {}) }
}
