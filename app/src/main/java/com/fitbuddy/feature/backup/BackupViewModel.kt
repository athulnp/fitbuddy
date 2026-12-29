package com.fitbuddy.feature.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.data.backup.BackupCodec
import com.fitbuddy.data.backup.BackupFile
import com.fitbuddy.data.backup.BackupManager
import com.fitbuddy.data.backup.BackupSummary
import com.fitbuddy.data.backup.Decoded
import com.fitbuddy.data.backup.DocumentFiles
import com.fitbuddy.data.backup.FileProblem
import com.fitbuddy.data.backup.FileTooLargeException
import com.fitbuddy.data.backup.RestoreMode
import com.fitbuddy.data.backup.RestoreOutcome
import com.fitbuddy.data.backup.RestoreResult
import com.fitbuddy.data.backup.summary
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BackupBusy { EXPORTING, READING, RESTORING }

sealed interface BackupMessage {
    data object Exported : BackupMessage
    data object ExportFailed : BackupMessage
    data class Problem(val problem: FileProblem) : BackupMessage
    data object WorkoutInProgress : BackupMessage
    data object RestoreFailed : BackupMessage
    data class Restored(val result: RestoreResult) : BackupMessage
}

/** A valid backup waiting for the user to choose Merge or Replace. */
data class PendingRestore(val file: BackupFile, val summary: BackupSummary)

data class BackupUiState(
    val busy: BackupBusy? = null,
    val pending: PendingRestore? = null,
    val message: BackupMessage? = null,
)

class BackupViewModel(
    private val manager: BackupManager,
    private val files: DocumentFiles,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    fun exportTo(uri: Uri) = run(BackupBusy.EXPORTING) {
        val message = try {
            files.writeText(uri, manager.createBackup())
            BackupMessage.Exported
        } catch (_: IOException) {
            BackupMessage.ExportFailed
        } catch (_: SecurityException) {
            BackupMessage.ExportFailed
        }
        _uiState.update { it.copy(message = message) }
    }

    fun open(uri: Uri) = run(BackupBusy.READING) {
        val text = try {
            files.readText(uri, BackupCodec.MAX_BACKUP_BYTES)
        } catch (_: FileTooLargeException) {
            return@run fail(FileProblem.TooLarge)
        } catch (_: IOException) {
            return@run fail(FileProblem.Unreadable)
        } catch (_: SecurityException) {
            return@run fail(FileProblem.Unreadable)
        }
        when (val decoded = manager.readBackup(text)) {
            is Decoded.Ok -> _uiState.update { it.copy(pending = PendingRestore(decoded.value, decoded.value.summary()), message = null) }
            is Decoded.Failed -> fail(decoded.problem)
        }
    }

    fun restore(mode: RestoreMode) {
        val pending = _uiState.value.pending ?: return
        run(BackupBusy.RESTORING) {
            val message = try {
                when (val outcome = manager.restore(pending.file, mode)) {
                    is RestoreOutcome.Done -> BackupMessage.Restored(outcome.result)
                    RestoreOutcome.WorkoutInProgress -> BackupMessage.WorkoutInProgress
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The transaction rolled back, so the database is unchanged.
                BackupMessage.RestoreFailed
            }
            _uiState.update {
                it.copy(message = message, pending = if (message is BackupMessage.Restored) null else it.pending)
            }
        }
    }

    fun cancelRestore() = _uiState.update { it.copy(pending = null) }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    private fun fail(problem: FileProblem) = _uiState.update { it.copy(pending = null, message = BackupMessage.Problem(problem)) }

    /** One operation at a time; the buttons are disabled while [BackupUiState.busy] is set. */
    private fun run(busy: BackupBusy, block: suspend () -> Unit) {
        if (_uiState.value.busy != null) return
        _uiState.update { it.copy(busy = busy, message = null) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _uiState.update { it.copy(busy = null) }
            }
        }
    }

    companion object {
        fun factory(manager: BackupManager, files: DocumentFiles) = viewModelFactory {
            initializer { BackupViewModel(manager, files) }
        }
    }
}
