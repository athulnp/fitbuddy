package com.fitbuddy.feature.backup

import android.net.Uri
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.data.backup.BackupCodec
import com.fitbuddy.data.backup.SharedDay
import com.fitbuddy.data.backup.SharedExercise
import com.fitbuddy.data.backup.SharedWorkout
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.feature.share.ImportWorkoutScreen
import com.fitbuddy.testing.TestAppState
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val container get() = TestAppState.container
    private val file = File(context.cacheDir, "backup-flow-test.json")
    private val uri = Uri.fromFile(file)

    @After
    fun tearDown() {
        file.delete()
    }

    private fun waitFor(matcher: SemanticsMatcher) = composeRule.waitUntil(timeoutMillis = 10_000) {
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    /** The real screen content, driven by a view model that reads and writes [uri] directly (no system file picker). */
    private fun showBackupScreen(): BackupViewModel {
        val viewModel = BackupViewModel(container.backupManager, container.documentFiles)
        composeRule.setContent {
            FitBuddyTheme {
                val state by viewModel.uiState.collectAsState()
                BackupContent(
                    state = state,
                    onBack = {},
                    onExport = { viewModel.exportTo(uri) },
                    onOpen = { viewModel.open(uri) },
                    onRestore = viewModel::restore,
                    onCancelRestore = viewModel::cancelRestore,
                    onDismissMessage = viewModel::dismissMessage,
                )
            }
        }
        return viewModel
    }

    @Test
    fun profileOpensBackupAndRestore() {
        TestAppState.reset(onboardingCompleted = true)
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
        composeRule.onNodeWithTag("nav_profile").performClick()
        waitFor(hasTestTag("screen_profile"))
        composeRule.onNodeWithTag("screen_profile").performScrollToNode(hasTestTag("profile_backup"))
        composeRule.onNodeWithTag("profile_backup").performClick()
        waitFor(hasTestTag("backup_export"))
        composeRule.onNodeWithTag("backup_open").assert(hasText("Choose backup file"))
    }

    @Test
    fun exportThenReplaceRestoresTheDeletedData() {
        TestAppState.reset(onboardingCompleted = true)
        runBlocking { container.measurementRepository.add(MeasurementType.BODY_WEIGHT, 81.2, System.currentTimeMillis()) }
        showBackupScreen()

        composeRule.onNodeWithTag("backup_export").performClick()
        waitFor(hasTestTag("backup_success"))
        composeRule.onNodeWithTag("backup_dismiss").performClick()

        // Lose the data, then restore it from the file.
        TestAppState.reset(onboardingCompleted = true)
        composeRule.onNodeWithTag("backup_open").performClick()
        waitFor(hasTestTag("backup_preview"))
        composeRule.onNodeWithTag("backup_preview").assert(hasAnyDescendant(hasText("1 measurement", substring = true)))
        composeRule.onNodeWithTag("backup_replace").performClick()
        composeRule.onNodeWithTag("backup_replace_confirm").performClick()
        waitFor(hasTestTag("backup_success"))
        composeRule.onNodeWithTag("backup_success").assert(hasAnyDescendant(hasText("Measurements: 1 added, 0 already here", substring = true)))

        val restored = runBlocking { container.measurementRepository.observe(MeasurementType.BODY_WEIGHT).first() }
        assertEquals(81.2, restored.single().value, 0.001)
    }

    @Test
    fun aFileThatIsNotABackupIsExplainedAndNothingChanges() {
        TestAppState.reset(onboardingCompleted = true)
        file.writeText(BackupCodec.encode(SharedWorkout(name = "Legs", splitType = SplitType.CUSTOM, days = emptyList())))
        showBackupScreen()

        composeRule.onNodeWithTag("backup_open").performClick()
        waitFor(hasTestTag("backup_error"))
        composeRule.onNodeWithTag("backup_error").assert(hasAnyDescendant(hasText("This is a shared workout, not a backup", substring = true)))
    }

    @Test
    fun aSharedWorkoutIsPreviewedAndSavedAsANewPlan() {
        TestAppState.reset(onboardingCompleted = true)
        val shared = SharedWorkout(
            name = "Friend's push day",
            splitType = SplitType.PUSH_PULL_LEGS,
            days = listOf(SharedDay("Push", listOf(SharedExercise("EX004", "Bench press", 4, 6, 8, 120), SharedExercise("EX999", "Unknown", 3, 10, 10, 60)))),
        )
        file.writeText(BackupCodec.encode(shared))
        var savedId: Long? = null
        composeRule.setContent { FitBuddyTheme { ImportWorkoutScreen(uri = uri.toString(), onBack = {}, onSaved = { savedId = it }) } }

        waitFor(hasTestTag("import_name"))
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("import_unknown"))
        composeRule.onNodeWithTag("import_unknown").assert(hasText("1 exercise isn't in your library and will be left out."))
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("import_save"))
        composeRule.onNodeWithTag("import_save").performClick()
        composeRule.waitUntil(10_000) { savedId != null }

        val plan = runBlocking { container.workoutPlanRepository.observePlans().first() }.single { it.id == savedId }
        assertEquals("Friend's push day", plan.name)
        val exercise = plan.days.single().exercises.single()
        assertEquals(4, exercise.targets.sets)
        assertNull(exercise.targets.targetWeightKg)
    }
}
