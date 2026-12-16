package com.fitbuddy.feature.profile.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.fitbuddy.R
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.OptionCard
import com.fitbuddy.core.designsystem.component.descriptionRes
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.validation.ProfileError
import com.fitbuddy.domain.validation.ProfileRules

// Stateless form sections. Each takes the whole draft and reports a new one, so
// onboarding steps and the Edit profile screen compose them freely.

@Composable
fun BasicInfoSection(
    draft: ProfileDraft,
    errors: Set<ProfileError>,
    currentYear: Int,
    onChange: (ProfileDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        FormTextField(
            value = draft.name,
            onValueChange = { onChange(draft.copy(name = it)) },
            label = stringResource(R.string.field_name),
            supporting = stringResource(R.string.field_name_hint),
            error = errorText(ProfileError.NAME_TOO_LONG, errors, currentYear),
            capitalization = KeyboardCapitalization.Words,
            testTag = "field_name",
        )
        FormTextField(
            value = draft.birthYear,
            onValueChange = { onChange(draft.copy(birthYear = it.digitsOnly(4))) },
            label = stringResource(R.string.field_birth_year),
            supporting = stringResource(R.string.optional),
            error = errorText(ProfileError.BIRTH_YEAR_OUT_OF_RANGE, errors, currentYear),
            keyboardType = KeyboardType.Number,
            testTag = "field_birth_year",
        )
        FormTextField(
            value = draft.heightCm,
            onValueChange = { onChange(draft.copy(heightCm = it.digitsOnly(3))) },
            label = stringResource(R.string.field_height_cm),
            supporting = stringResource(R.string.optional),
            error = errorText(ProfileError.HEIGHT_OUT_OF_RANGE, errors, currentYear),
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
            testTag = "field_height",
        )
    }
}

@Composable
fun GoalsSection(draft: ProfileDraft, onChange: (ProfileDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        FitnessGoal.entries.forEach { goal ->
            OptionCard(
                title = stringResource(goal.labelRes()),
                selected = goal in draft.goals,
                onClick = { onChange(draft.copy(goals = draft.goals.toggle(goal))) },
                multiSelect = true,
                modifier = Modifier.testTag("goal_$goal"),
            )
        }
    }
}

@Composable
fun ExperienceSection(draft: ProfileDraft, onChange: (ProfileDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        ExperienceLevel.entries.forEach { level ->
            OptionCard(
                title = stringResource(level.labelRes()),
                description = stringResource(level.descriptionRes()),
                selected = draft.experience == level,
                // Tapping the selected option again clears it, since the question is optional.
                onClick = { onChange(draft.copy(experience = level.takeUnless { draft.experience == it })) },
                modifier = Modifier.testTag("experience_$level"),
            )
        }
    }
}

@Composable
fun AvailabilitySection(
    draft: ProfileDraft,
    errors: Set<ProfileError>,
    currentYear: Int,
    onChange: (ProfileDraft) -> Unit,
) {
    Column {
        FieldLabel(stringResource(R.string.field_days_per_week))
        ChipGroup(
            options = ProfileRules.DAYS_PER_WEEK.toList(),
            isSelected = { it == draft.daysPerWeek },
            label = { it.toString() },
            onToggle = { onChange(draft.copy(daysPerWeek = it.takeUnless { draft.daysPerWeek == it })) },
            testTagPrefix = "days_",
        )
        ErrorText(errorText(ProfileError.DAYS_PER_WEEK_OUT_OF_RANGE, errors, currentYear))
        Spacer(Modifier.height(Spacing.lg))
        FieldLabel(stringResource(R.string.field_session_minutes))
        ChipGroup(
            options = ProfileDraft.SESSION_MINUTE_OPTIONS,
            isSelected = { it == draft.sessionMinutes },
            label = { stringResource(R.string.minutes_value, it) },
            onToggle = { onChange(draft.copy(sessionMinutes = it.takeUnless { draft.sessionMinutes == it })) },
            testTagPrefix = "minutes_",
        )
        ErrorText(errorText(ProfileError.SESSION_MINUTES_OUT_OF_RANGE, errors, currentYear))
    }
}

@Composable
fun PreferencesSection(
    draft: ProfileDraft,
    errors: Set<ProfileError>,
    currentYear: Int,
    onChange: (ProfileDraft) -> Unit,
) {
    Column {
        FieldLabel(stringResource(R.string.field_focus_muscles))
        ChipGroup(
            options = MuscleGroup.entries,
            isSelected = { it in draft.preferredMuscles },
            label = { stringResource(it.labelRes()) },
            onToggle = { onChange(draft.copy(preferredMuscles = draft.preferredMuscles.toggle(it))) },
        )
        Spacer(Modifier.height(Spacing.lg))
        FieldLabel(stringResource(R.string.field_avoid_movements))
        HintText(stringResource(R.string.field_avoid_movements_hint))
        ChipGroup(
            options = MovementPattern.entries,
            isSelected = { it in draft.avoidedMovements },
            label = { stringResource(it.labelRes()) },
            onToggle = { onChange(draft.copy(avoidedMovements = draft.avoidedMovements.toggle(it))) },
        )
        Spacer(Modifier.height(Spacing.lg))
        FormTextField(
            value = draft.limitationsNote,
            onValueChange = { onChange(draft.copy(limitationsNote = it)) },
            label = stringResource(R.string.field_limitations_note),
            supporting = stringResource(R.string.field_limitations_note_hint),
            error = errorText(ProfileError.NOTE_TOO_LONG, errors, currentYear),
            capitalization = KeyboardCapitalization.Sentences,
            singleLine = false,
            imeAction = ImeAction.Default,
        )
    }
}

@Composable
private fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    supporting: String,
    error: String?,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    singleLine: Boolean = true,
    testTag: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        supportingText = { Text(error ?: supporting) },
        isError = error != null,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization,
            imeAction = imeAction,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = Spacing.xs),
    )
}

@Composable
private fun HintText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = Spacing.sm),
    )
}

@Composable
private fun ErrorText(text: String?) {
    if (text != null) {
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun errorText(error: ProfileError, errors: Set<ProfileError>, currentYear: Int): String? {
    if (error !in errors) return null
    return when (error) {
        ProfileError.NAME_TOO_LONG -> stringResource(R.string.error_name_too_long)
        ProfileError.BIRTH_YEAR_OUT_OF_RANGE -> ProfileRules.birthYearRange(currentYear).let {
            stringResource(R.string.error_birth_year, it.first, it.last)
        }
        ProfileError.HEIGHT_OUT_OF_RANGE -> stringResource(R.string.error_height)
        ProfileError.DAYS_PER_WEEK_OUT_OF_RANGE -> stringResource(R.string.error_days)
        ProfileError.SESSION_MINUTES_OUT_OF_RANGE -> stringResource(R.string.error_minutes)
        ProfileError.NOTE_TOO_LONG -> stringResource(R.string.error_note_too_long)
    }
}

private fun String.digitsOnly(maxLength: Int) = filter { it.isDigit() }.take(maxLength)
