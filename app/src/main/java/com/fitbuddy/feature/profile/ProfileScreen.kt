package com.fitbuddy.feature.profile

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.BuildConfig
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.MilestonePlaceholder
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.WeightUnit

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = viewModel(
        factory = ProfileViewModel.factory(appContainer().userPreferencesRepository),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileContent(uiState = uiState, onWeightUnitSelected = viewModel::onWeightUnitSelected)
}

@Composable
fun ProfileContent(
    uiState: ProfileUiState,
    onWeightUnitSelected: (WeightUnit) -> Unit,
) {
    FitBuddyScreen(
        title = stringResource(R.string.nav_profile),
        testTag = "screen_profile",
    ) {
        item(key = "fitness_profile") {
            MilestonePlaceholder(
                title = stringResource(R.string.profile_fitness_title),
                description = stringResource(R.string.profile_fitness_description),
                milestone = 2,
            )
        }
        item(key = "units") {
            UnitsCard(selected = uiState.weightUnit, onSelected = onWeightUnitSelected)
        }
        item(key = "backup") {
            MilestonePlaceholder(
                title = stringResource(R.string.profile_backup_title),
                description = stringResource(R.string.profile_backup_description),
                milestone = 9,
            )
        }
        item(key = "about") {
            FitBuddyCard {
                SectionTitle(stringResource(R.string.profile_about_title))
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.profile_about_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.profile_about_offline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitsCard(selected: WeightUnit?, onSelected: (WeightUnit) -> Unit) {
    FitBuddyCard {
        SectionTitle(stringResource(R.string.profile_units_title))
        Spacer(Modifier.height(Spacing.md))
        val units = WeightUnit.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            units.forEachIndexed { index, unit ->
                SegmentedButton(
                    selected = unit == selected,
                    onClick = { onSelected(unit) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = units.size),
                    modifier = Modifier
                        .heightIn(min = TouchTarget.minimum)
                        .testTag("unit_${unit.name.lowercase()}"),
                ) {
                    Text(
                        stringResource(
                            when (unit) {
                                WeightUnit.KG -> R.string.unit_kg
                                WeightUnit.LB -> R.string.unit_lb
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun ProfileScreenPreview() {
    FitBuddyTheme {
        ProfileContent(uiState = ProfileUiState(weightUnit = WeightUnit.KG), onWeightUnitSelected = {})
    }
}
