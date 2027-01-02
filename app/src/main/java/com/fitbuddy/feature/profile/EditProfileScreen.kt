package com.fitbuddy.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.core.designsystem.component.PrimaryButton
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.feature.profile.form.AvailabilitySection
import com.fitbuddy.feature.profile.form.BasicInfoSection
import com.fitbuddy.feature.profile.form.ExperienceSection
import com.fitbuddy.feature.profile.form.GoalsSection
import com.fitbuddy.feature.profile.form.PreferencesSection
import java.time.Year

@Composable
fun EditProfileScreen(onDone: () -> Unit) {
    val viewModel: EditProfileViewModel = viewModel(
        factory = EditProfileViewModel.factory(appContainer().userProfileRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onDone() }

    val currentYear = Year.now().value
    Column(Modifier.fillMaxSize().imePadding().testTag("screen_edit_profile")) {
        FitBuddyTopBar(title = stringResource(R.string.profile_edit_title), onBack = onDone)
        if (state.isLoading) return@Column
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl),
        ) {
            item(key = "basic") {
                BasicInfoSection(state.draft, state.errors, currentYear, viewModel::updateDraft)
            }
            item(key = "goals") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SectionTitle(stringResource(R.string.section_goals))
                    GoalsSection(state.draft, viewModel::updateDraft)
                }
            }
            item(key = "experience") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SectionTitle(stringResource(R.string.section_experience))
                    ExperienceSection(state.draft, viewModel::updateDraft)
                }
            }
            item(key = "availability") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SectionTitle(stringResource(R.string.section_availability))
                    AvailabilitySection(state.draft, state.errors, currentYear, viewModel::updateDraft)
                }
            }
            item(key = "preferences") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SectionTitle(stringResource(R.string.section_preferences))
                    PreferencesSection(state.draft, state.errors, currentYear, viewModel::updateDraft)
                }
            }
            if (state.saveFailed) {
                item(key = "save_failed") {
                    Text(stringResource(R.string.error_save_failed), color = MaterialTheme.colorScheme.error)
                }
            }
        }
        PrimaryButton(
            onClick = viewModel::save,
            enabled = !state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screenGutter, vertical = Spacing.md)
                .heightIn(min = TouchTarget.workoutControl)
                .testTag("profile_save"),
        ) { Text(stringResource(R.string.action_save)) }
    }
}
