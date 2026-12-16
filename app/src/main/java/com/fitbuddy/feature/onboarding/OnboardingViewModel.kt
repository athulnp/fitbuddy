package com.fitbuddy.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.repository.LocationRepository
import com.fitbuddy.domain.repository.SetupRepository
import com.fitbuddy.domain.validation.ProfileError
import com.fitbuddy.feature.profile.form.ProfileDraft
import com.fitbuddy.feature.profile.form.toggle
import java.time.Year
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OnboardingStep {
    WELCOME, PROFILE, GOALS, EXPERIENCE, LOCATIONS, EQUIPMENT, AVAILABILITY, PREFERENCES;

    companion object {
        /** Steps after the welcome page, all optional; drives the "Step x of y" indicator. */
        val QUESTION_COUNT = entries.size - 1
    }
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val draft: ProfileDraft = ProfileDraft(),
    val locations: List<NewLocation> = emptyList(),
    val equipmentLocationIndex: Int = 0,
    val catalog: List<Equipment> = emptyList(),
    val errors: Set<ProfileError> = emptySet(),
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
)

/**
 * Holds onboarding answers in memory and writes them in one transaction at the end.
 * [locationNames] supplies localized default names, keeping resources out of the ViewModel.
 */
class OnboardingViewModel(
    private val setupRepository: SetupRepository,
    locationRepository: LocationRepository,
    private val locationNames: Map<LocationType, String>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val currentYear: () -> Int = { Year.now().value },
) : ViewModel() {

    private val state = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            locationRepository.observeEquipmentCatalog().collect { catalog ->
                state.update { it.copy(catalog = catalog) }
            }
        }
    }

    fun updateDraft(draft: ProfileDraft) = state.update {
        // Errors only appear after a failed Next; from then on they update as the user types.
        it.copy(draft = draft, errors = if (it.errors.isEmpty()) emptySet() else draft.validate(currentYear()))
    }

    fun toggleLocationType(type: LocationType) = state.update { s ->
        val existing = s.locations.indexOfFirst { it.type == type }
        val locations = if (existing >= 0) {
            s.locations.filterIndexed { index, _ -> index != existing }
        } else {
            s.locations + NewLocation(type, locationNames.getValue(type), EquipmentCatalog.defaultEquipmentFor(type))
        }
        s.copy(locations = locations, equipmentLocationIndex = 0)
    }

    fun addCustomLocation(name: String) {
        if (name.isBlank()) return
        state.update {
            it.copy(locations = it.locations + NewLocation(LocationType.CUSTOM, name.trim(), emptySet()))
        }
    }

    fun removeLocation(index: Int) = state.update { s ->
        s.copy(locations = s.locations.filterIndexed { i, _ -> i != index }, equipmentLocationIndex = 0)
    }

    fun selectEquipmentLocation(index: Int) = state.update { it.copy(equipmentLocationIndex = index) }

    fun toggleEquipment(equipmentId: String) = state.update { s ->
        val index = s.equipmentLocationIndex
        s.copy(
            locations = s.locations.mapIndexed { i, location ->
                if (i == index) location.copy(equipmentIds = location.equipmentIds.toggle(equipmentId)) else location
            },
        )
    }

    fun next() {
        val s = state.value
        if (s.step == OnboardingStep.PROFILE || s.step == OnboardingStep.PREFERENCES) {
            val errors = s.draft.validate(currentYear())
            if (errors.isNotEmpty()) {
                state.update { it.copy(errors = errors) }
                return
            }
        }
        advance()
    }

    fun back() = state.update { s ->
        if (s.step == OnboardingStep.WELCOME) s else s.copy(step = OnboardingStep.entries[s.step.ordinal - 1])
    }

    /** Leaves the current question unanswered and moves on. */
    fun skip() {
        state.update { s ->
            val draft = s.draft
            val cleared = when (s.step) {
                OnboardingStep.WELCOME -> s
                OnboardingStep.PROFILE -> s.copy(draft = draft.copy(name = "", birthYear = "", heightCm = ""))
                OnboardingStep.GOALS -> s.copy(draft = draft.copy(goals = emptySet()))
                OnboardingStep.EXPERIENCE -> s.copy(draft = draft.copy(experience = null))
                OnboardingStep.LOCATIONS -> s.copy(locations = emptyList())
                // Skipping equipment keeps the suggested defaults rather than assuming nothing is available.
                OnboardingStep.EQUIPMENT -> s.copy(
                    locations = s.locations.map { it.copy(equipmentIds = EquipmentCatalog.defaultEquipmentFor(it.type)) },
                )
                OnboardingStep.AVAILABILITY -> s.copy(draft = draft.copy(daysPerWeek = null, sessionMinutes = null))
                OnboardingStep.PREFERENCES -> s.copy(
                    draft = draft.copy(avoidedMovements = emptySet(), preferredMuscles = emptySet(), limitationsNote = ""),
                )
            }
            cleared.copy(errors = emptySet())
        }
        advance()
    }

    /** "Skip for now" on the welcome page: finish with every question unanswered. */
    fun skipAll() = finish()

    fun retrySave() = finish()

    private fun advance() {
        val step = state.value.step
        if (step == OnboardingStep.entries.last()) {
            finish()
        } else {
            state.update { it.copy(step = OnboardingStep.entries[step.ordinal + 1]) }
        }
    }

    private fun finish() {
        val s = state.value
        if (s.isSaving) return
        val errors = s.draft.validate(currentYear())
        if (errors.isNotEmpty()) {
            state.update { it.copy(errors = errors, step = firstStepWith(errors)) }
            return
        }
        // Every user needs somewhere to train; with no answer, start at home with bodyweight only.
        val locations = s.locations.ifEmpty {
            listOf(NewLocation(LocationType.HOME, locationNames.getValue(LocationType.HOME), emptySet()))
        }
        state.update { it.copy(isSaving = true, saveFailed = false) }
        viewModelScope.launch {
            val now = clock()
            runCatching { setupRepository.completeSetup(s.draft.toProfile(createdAt = now, updatedAt = now), locations) }
                .onFailure { state.update { it.copy(isSaving = false, saveFailed = true) } }
            // On success the app leaves onboarding as soon as the completion flag is stored.
        }
    }

    private fun firstStepWith(errors: Set<ProfileError>): OnboardingStep =
        if (errors == setOf(ProfileError.NOTE_TOO_LONG)) OnboardingStep.PREFERENCES else OnboardingStep.PROFILE

    companion object {
        fun factory(
            setupRepository: SetupRepository,
            locationRepository: LocationRepository,
            locationNames: Map<LocationType, String>,
        ) = viewModelFactory {
            initializer { OnboardingViewModel(setupRepository, locationRepository, locationNames) }
        }
    }
}
