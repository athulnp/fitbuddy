package com.fitbuddy.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.repository.UserProfileRepository
import com.fitbuddy.domain.validation.ProfileError
import com.fitbuddy.feature.profile.form.ProfileDraft
import java.time.Year
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditProfileUiState(
    val isLoading: Boolean = true,
    val draft: ProfileDraft = ProfileDraft(),
    val errors: Set<ProfileError> = emptySet(),
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val saved: Boolean = false,
)

class EditProfileViewModel(
    private val repository: UserProfileRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val currentYear: () -> Int = { Year.now().value },
) : ViewModel() {

    private val state = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = state.asStateFlow()

    /** Kept so saving preserves the original creation time. */
    private var createdAt: Long? = null

    init {
        // Load once: the form is a snapshot being edited, not a live view.
        viewModelScope.launch {
            val profile = repository.observeProfile().first()
            createdAt = profile?.createdAtEpochMillis
            state.update {
                it.copy(isLoading = false, draft = profile?.let(ProfileDraft::from) ?: ProfileDraft())
            }
        }
    }

    fun updateDraft(draft: ProfileDraft) = state.update {
        it.copy(draft = draft, errors = if (it.errors.isEmpty()) emptySet() else draft.validate(currentYear()))
    }

    fun save() {
        val s = state.value
        if (s.isLoading || s.isSaving) return
        val errors = s.draft.validate(currentYear())
        if (errors.isNotEmpty()) {
            state.update { it.copy(errors = errors) }
            return
        }
        state.update { it.copy(isSaving = true, saveFailed = false) }
        viewModelScope.launch {
            val now = clock()
            runCatching { repository.saveProfile(s.draft.toProfile(createdAt = createdAt ?: now, updatedAt = now)) }
                .onSuccess { state.update { it.copy(isSaving = false, saved = true) } }
                .onFailure { state.update { it.copy(isSaving = false, saveFailed = true) } }
        }
    }

    companion object {
        fun factory(repository: UserProfileRepository) = viewModelFactory {
            initializer { EditProfileViewModel(repository) }
        }
    }
}
