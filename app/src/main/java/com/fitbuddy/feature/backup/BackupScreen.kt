package com.fitbuddy.feature.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.core.designsystem.component.PrimaryButton
import com.fitbuddy.core.designsystem.component.SecondaryButton
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.data.backup.BackupSummary
import com.fitbuddy.data.backup.FileProblem
import com.fitbuddy.data.backup.RestoreMode
import com.fitbuddy.data.backup.RestoreResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** SAF lets the user save or open the file anywhere: local storage, Drive, a USB stick. */
private const val BACKUP_MIME = "application/json"
private val OPEN_MIME_TYPES = arrayOf("application/json", "application/octet-stream", "text/plain")

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val container = appContainer()
    val viewModel: BackupViewModel = viewModel(factory = BackupViewModel.factory(container.backupManager, container.documentFiles))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME)) { uri ->
        if (uri != null) viewModel.exportTo(uri)
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.open(uri)
    }

    BackupContent(
        state = state,
        onBack = onBack,
        onExport = { createFile.launch("fitbuddy-backup-${LocalDate.now()}.json") },
        onOpen = { openFile.launch(OPEN_MIME_TYPES) },
        onRestore = viewModel::restore,
        onCancelRestore = viewModel::cancelRestore,
        onDismissMessage = viewModel::dismissMessage,
    )
}

@Composable
fun BackupContent(
    state: BackupUiState,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onOpen: () -> Unit,
    onRestore: (RestoreMode) -> Unit,
    onCancelRestore: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    val idle = state.busy == null

    Column(Modifier.fillMaxSize().testTag("screen_backup")) {
        FitBuddyTopBar(title = stringResource(R.string.profile_backup_title), onBack = onBack)
        if (!idle) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("backup_busy"))
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            state.message?.let { message ->
                item(key = "message") { MessageCard(message, onDismissMessage) }
            }
            val pending = state.pending
            if (pending != null) {
                item(key = "preview") {
                    PreviewCard(
                        summary = pending.summary,
                        enabled = idle,
                        onMerge = { onRestore(RestoreMode.MERGE) },
                        onReplace = { confirmReplace = true },
                        onCancel = onCancelRestore,
                    )
                }
            } else {
                item(key = "export") {
                    BackupCard {
                        SectionTitle(stringResource(R.string.backup_export_title))
                        BodyText(stringResource(R.string.backup_export_body))
                        PrimaryButton(
                            onClick = onExport,
                            enabled = idle,
                            modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("backup_export"),
                        ) { Text(stringResource(R.string.backup_export_action)) }
                    }
                }
                item(key = "restore") {
                    BackupCard {
                        SectionTitle(stringResource(R.string.backup_restore_title))
                        BodyText(stringResource(R.string.backup_restore_body))
                        SecondaryButton(
                            onClick = onOpen,
                            enabled = idle,
                            modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("backup_open"),
                        ) { Text(stringResource(R.string.backup_restore_action)) }
                    }
                }
            }
            state.busy?.let { busy ->
                item(key = "busy_text") {
                    BodyText(
                        stringResource(
                            when (busy) {
                                BackupBusy.EXPORTING -> R.string.backup_exporting
                                BackupBusy.READING -> R.string.backup_reading
                                BackupBusy.RESTORING -> R.string.backup_restoring
                            },
                        ),
                    )
                }
            }
        }
    }

    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text(stringResource(R.string.backup_replace_confirm_title)) },
            text = { Text(stringResource(R.string.backup_replace_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReplace = false
                        onRestore(RestoreMode.REPLACE)
                    },
                    modifier = Modifier.testTag("backup_replace_confirm"),
                ) { Text(stringResource(R.string.backup_replace_confirm_action), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun PreviewCard(summary: BackupSummary, enabled: Boolean, onMerge: () -> Unit, onReplace: () -> Unit, onCancel: () -> Unit) {
    BackupCard(Modifier.testTag("backup_preview")) {
        SectionTitle(stringResource(R.string.backup_preview_title, dateTimeText(summary.exportedAt)))
        val lines = buildList {
            if (summary.hasProfile) add(stringResource(R.string.backup_preview_profile))
            if (summary.locations > 0) add(pluralStringResource(R.plurals.backup_count_locations, summary.locations, summary.locations))
            if (summary.plans > 0) add(pluralStringResource(R.plurals.backup_count_plans, summary.plans, summary.plans))
            if (summary.workouts > 0) add(pluralStringResource(R.plurals.backup_count_workouts, summary.workouts, summary.workouts))
            if (summary.records > 0) add(pluralStringResource(R.plurals.backup_count_records, summary.records, summary.records))
            if (summary.measurements > 0) add(pluralStringResource(R.plurals.backup_count_measurements, summary.measurements, summary.measurements))
        }
        if (lines.isEmpty()) BodyText(stringResource(R.string.backup_preview_nothing))
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }

        SectionTitle(stringResource(R.string.backup_merge_title))
        BodyText(stringResource(R.string.backup_merge_body))
        PrimaryButton(
            onClick = onMerge,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("backup_merge"),
        ) { Text(stringResource(R.string.backup_merge_title)) }

        SectionTitle(stringResource(R.string.backup_replace_title))
        BodyText(stringResource(R.string.backup_replace_body))
        SecondaryButton(
            onClick = onReplace,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("backup_replace"),
        ) { Text(stringResource(R.string.backup_replace_title)) }

        TextButton(
            onClick = onCancel,
            enabled = enabled,
            modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("backup_cancel"),
        ) { Text(stringResource(R.string.action_cancel)) }
    }
}

@Composable
private fun MessageCard(message: BackupMessage, onDismiss: () -> Unit) {
    val isError = message !is BackupMessage.Exported && message !is BackupMessage.Restored
    BackupCard(Modifier.testTag(if (isError) "backup_error" else "backup_success")) {
        when (message) {
            is BackupMessage.Restored -> RestoredText(message.result)
            else -> Text(
                text = when (message) {
                    BackupMessage.Exported -> stringResource(R.string.backup_export_done)
                    BackupMessage.ExportFailed -> stringResource(R.string.backup_export_failed)
                    is BackupMessage.Problem -> fileProblemText(message.problem)
                    BackupMessage.WorkoutInProgress -> stringResource(R.string.backup_problem_active_workout)
                    BackupMessage.RestoreFailed -> stringResource(R.string.backup_problem_failed)
                    is BackupMessage.Restored -> ""
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.error else Color.Unspecified,
            )
        }
        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = TouchTarget.minimum).testTag("backup_dismiss")) {
            Text(stringResource(R.string.action_ok))
        }
    }
}

@Composable
private fun RestoredText(result: RestoreResult) {
    SectionTitle(stringResource(R.string.backup_done_title))
    val lines = buildList {
        if (result.profileRestored) add(stringResource(R.string.backup_done_profile))
        if (result.locationsAdded > 0) add(stringResource(R.string.backup_done_locations, result.locationsAdded))
        if (result.plansAdded + result.plansSkipped > 0) add(stringResource(R.string.backup_done_plans, result.plansAdded, result.plansSkipped))
        if (result.workoutsAdded + result.workoutsSkipped > 0) {
            add(stringResource(R.string.backup_done_workouts, result.workoutsAdded, result.workoutsSkipped))
        }
        if (result.measurementsAdded + result.measurementsSkipped > 0) {
            add(stringResource(R.string.backup_done_measurements, result.measurementsAdded, result.measurementsSkipped))
        }
    }
    val nothingNew = !result.profileRestored && result.locationsAdded + result.plansAdded + result.workoutsAdded + result.measurementsAdded == 0
    if (nothingNew) BodyText(stringResource(R.string.backup_done_nothing))
    lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
fun fileProblemText(problem: FileProblem): String = stringResource(
    when (problem) {
        FileProblem.TooLarge -> R.string.file_problem_too_large
        FileProblem.Unreadable -> R.string.file_problem_unreadable
        FileProblem.NotFitBuddyFile -> R.string.file_problem_not_fitbuddy
        FileProblem.SharedWorkoutNotBackup -> R.string.file_problem_shared_not_backup
        FileProblem.BackupNotSharedWorkout -> R.string.file_problem_backup_not_shared
        is FileProblem.NewerVersion -> R.string.file_problem_newer
        FileProblem.Damaged -> R.string.file_problem_damaged
        FileProblem.NoKnownExercises -> R.string.file_problem_no_known_exercises
        is FileProblem.Inconsistent -> when (problem.issue) {
            FileProblem.Issue.UNKNOWN_EXERCISE -> R.string.file_problem_unknown_exercise
            FileProblem.Issue.UNKNOWN_EQUIPMENT -> R.string.file_problem_unknown_equipment
            else -> R.string.file_problem_inconsistent
        }
    },
)

@Composable
private fun BackupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    FitBuddyCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
    }
}

@Composable
private fun BodyText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun dateTimeText(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
