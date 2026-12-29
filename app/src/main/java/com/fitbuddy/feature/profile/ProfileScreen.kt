package com.fitbuddy.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.BuildConfig
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ActionCard
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyScreen
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutLocation

@Composable
fun ProfileScreen(
    onEditProfile: () -> Unit,
    onManageLocations: () -> Unit,
    onManageMedia: () -> Unit,
    onOpenBackup: () -> Unit,
) {
    val container = appContainer()
    val viewModel: ProfileViewModel = viewModel(
        factory = ProfileViewModel.factory(
            container.userPreferencesRepository,
            container.userProfileRepository,
            container.locationRepository,
        ),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileContent(
        uiState = uiState,
        onWeightUnitSelected = viewModel::onWeightUnitSelected,
        onEditProfile = onEditProfile,
        onManageLocations = onManageLocations,
        onManageMedia = onManageMedia,
        onOpenBackup = onOpenBackup,
    )
}

@Composable
fun ProfileContent(
    uiState: ProfileUiState,
    onWeightUnitSelected: (WeightUnit) -> Unit,
    onEditProfile: () -> Unit,
    onManageLocations: () -> Unit,
    onManageMedia: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
) {
    FitBuddyScreen(
        title = stringResource(R.string.nav_profile),
        testTag = "screen_profile",
    ) {
        item(key = "fitness_profile") {
            ProfileSummaryCard(profile = uiState.profile, onEdit = onEditProfile)
        }
        item(key = "locations") {
            LocationsSummaryCard(locations = uiState.locations, onManage = onManageLocations)
        }
        item(key = "units") {
            UnitsCard(selected = uiState.weightUnit, onSelected = onWeightUnitSelected)
        }
        item(key = "media") {
            ActionCard(
                title = stringResource(R.string.media_title),
                description = stringResource(R.string.media_description),
                actionLabel = stringResource(R.string.media_manage),
                onClick = onManageMedia,
                modifier = Modifier.testTag("profile_media"),
            )
        }
        item(key = "backup") {
            ActionCard(
                title = stringResource(R.string.profile_backup_title),
                description = stringResource(R.string.profile_backup_description),
                actionLabel = stringResource(R.string.backup_open),
                onClick = onOpenBackup,
                modifier = Modifier.testTag("profile_backup"),
            )
        }
        item(key = "about") {
            FitBuddyCard {
                SectionTitle(stringResource(R.string.profile_about_title))
                Spacer(Modifier.height(Spacing.xs))
                SecondaryText(stringResource(R.string.profile_about_version, BuildConfig.VERSION_NAME))
                SecondaryText(stringResource(R.string.profile_about_offline))
                var showCredits by rememberSaveable { mutableStateOf(false) }
                TextButton(
                    onClick = { showCredits = true },
                    modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("profile_credits"),
                ) { Text(stringResource(R.string.credits_open)) }
                if (showCredits) CreditsDialog(onDismiss = { showCredits = false })
            }
        }
    }
}

/** Attribution required by the CC BY-SA licence of the bundled demonstrations. */
@Composable
private fun CreditsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.credits_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.credits_everkinetic))
                Link("https://github.com/everkinetic/data")
                Text(stringResource(R.string.credits_wger))
                Link("https://wger.de")
                Text(stringResource(R.string.credits_changes))
                Link("https://creativecommons.org/licenses/by-sa/4.0/", stringResource(R.string.credits_licence))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun Link(url: String, label: String = url) {
    Text(
        buildAnnotatedString {
            withLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)))) {
                append(label)
            }
        },
    )
}

@Composable
private fun CardHeader(title: String, action: String, onAction: () -> Unit, actionTag: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(title, Modifier.weight(1f))
        TextButton(
            onClick = onAction,
            modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag(actionTag),
        ) { Text(action) }
    }
}

@Composable
private fun ProfileSummaryCard(profile: UserProfile?, onEdit: () -> Unit) {
    val notSet = stringResource(R.string.profile_not_set)
    FitBuddyCard {
        CardHeader(
            title = profile?.displayName ?: stringResource(R.string.profile_your_profile),
            action = stringResource(R.string.action_edit),
            onAction = onEdit,
            actionTag = "profile_edit",
        )
        SecondaryText(
            stringResource(
                R.string.profile_summary_experience,
                profile?.experience?.let { stringResource(it.labelRes()) } ?: notSet,
            ),
        )
        val goals = profile?.goals.orEmpty()
            .sortedBy { it.ordinal }
            .map { stringResource(it.labelRes()) }
        SecondaryText(stringResource(R.string.profile_summary_goals, goals.joinToString().ifEmpty { notSet }))
        val days = profile?.daysPerWeek
        val minutes = profile?.sessionMinutes
        if (days != null) {
            SecondaryText(
                if (minutes != null) {
                    stringResource(R.string.profile_summary_availability_minutes, days, minutes)
                } else {
                    stringResource(R.string.profile_summary_availability, days)
                },
            )
        }
    }
}

@Composable
private fun LocationsSummaryCard(locations: List<WorkoutLocation>, onManage: () -> Unit) {
    FitBuddyCard {
        CardHeader(
            title = stringResource(R.string.profile_locations_title),
            action = stringResource(R.string.action_manage),
            onAction = onManage,
            actionTag = "locations_manage",
        )
        locations.forEach { location ->
            SecondaryText("${location.name} · ${equipmentSummary(location)}")
        }
    }
}

@Composable
fun equipmentSummary(location: WorkoutLocation): String =
    if (location.equipmentIds.isEmpty()) {
        stringResource(R.string.equipment_bodyweight_only)
    } else {
        stringResource(R.string.equipment_count, location.equipmentIds.size)
    }

@Composable
private fun SecondaryText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
        ProfileContent(
            uiState = ProfileUiState(
                weightUnit = WeightUnit.KG,
                locations = listOf(WorkoutLocation(1, LocationType.HOME, "Home", setOf("dumbbells"))),
            ),
            onWeightUnitSelected = {},
            onEditProfile = {},
            onManageLocations = {},
        )
    }
}
