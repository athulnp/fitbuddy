package com.fitbuddy.feature.profile

import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import com.fitbuddy.core.designsystem.component.Tag
import com.fitbuddy.core.designsystem.component.SupportingText
import com.fitbuddy.core.designsystem.component.SecondaryButton
import com.fitbuddy.core.designsystem.component.IconBadge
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
                icon = R.drawable.ic_download,
                onClick = onManageMedia,
                modifier = Modifier.testTag("profile_media"),
            )
        }
        item(key = "backup") {
            ActionCard(
                title = stringResource(R.string.profile_backup_title),
                description = stringResource(R.string.profile_backup_description),
                actionLabel = stringResource(R.string.backup_open),
                icon = R.drawable.ic_backup,
                onClick = onOpenBackup,
                modifier = Modifier.testTag("profile_backup"),
            )
        }
        item(key = "about") {
            FitBuddyCard {
                SectionTitle(stringResource(R.string.profile_about_title))
                Spacer(Modifier.height(Spacing.xs))
                SupportingText(stringResource(R.string.profile_about_version, BuildConfig.VERSION_NAME))
                SupportingText(stringResource(R.string.profile_about_offline))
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
                Text(stringResource(R.string.credits_changes))
                Link("https://creativecommons.org/licenses/by-sa/4.0/", stringResource(R.string.credits_licence))
                Text(stringResource(R.string.credits_videos))
                Link("https://static.makehumancommunity.org")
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

/** Who this is: initial, name, and the answers that shape the plans. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileSummaryCard(profile: UserProfile?, onEdit: () -> Unit) {
    val name = profile?.displayName
    FitBuddyCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(
                Modifier.size(56.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (name.isNullOrBlank()) {
                    Icon(painterResource(R.drawable.ic_nav_profile), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(
                        name.take(1).uppercase(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                }
            }
            Text(
                name ?: stringResource(R.string.profile_your_profile),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SecondaryButton(onClick = onEdit, modifier = Modifier.testTag("profile_edit")) { Text(stringResource(R.string.action_edit)) }
        }
        val experience = profile?.experience
        val goals = profile?.goals.orEmpty().sortedBy { it.ordinal }.map { stringResource(it.labelRes()) }
        val days = profile?.daysPerWeek
        val minutes = profile?.sessionMinutes
        Spacer(Modifier.height(Spacing.md))
        if (experience == null && goals.isEmpty() && days == null) {
            SupportingText(stringResource(R.string.profile_incomplete))
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (experience != null) Tag(stringResource(experience.labelRes()))
                goals.forEach { Tag(it) }
                if (days != null) {
                    Tag(
                        if (minutes != null) stringResource(R.string.profile_summary_availability_minutes, days, minutes)
                        else stringResource(R.string.profile_summary_availability, days),
                    )
                }
            }
        }
    }
}

@Composable
private fun LocationsSummaryCard(locations: List<WorkoutLocation>, onManage: () -> Unit) {
    ActionCard(
        title = stringResource(R.string.profile_locations_title),
        description = locations.map { "${it.name} · ${equipmentSummary(it)}" }.joinToString("\n").ifEmpty { null },
        actionLabel = stringResource(R.string.action_manage),
        icon = R.drawable.ic_pin,
        onClick = onManage,
        modifier = Modifier.testTag("locations_manage"),
    )
}

@Composable
fun equipmentSummary(location: WorkoutLocation): String =
    if (location.equipmentIds.isEmpty()) {
        stringResource(R.string.equipment_bodyweight_only)
    } else {
        stringResource(R.string.equipment_count, location.equipmentIds.size)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitsCard(selected: WeightUnit?, onSelected: (WeightUnit) -> Unit) {
    FitBuddyCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            IconBadge(R.drawable.ic_scale)
            SectionTitle(stringResource(R.string.profile_units_title))
        }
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
