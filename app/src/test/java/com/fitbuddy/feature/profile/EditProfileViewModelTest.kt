package com.fitbuddy.feature.profile

import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.validation.ProfileError
import com.fitbuddy.testing.FakeProfileRepository
import com.fitbuddy.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EditProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val existing = UserProfile(displayName = "Sam", createdAtEpochMillis = 100, updatedAtEpochMillis = 100)
    private val repository = FakeProfileRepository(existing)
    private val viewModel by lazy { EditProfileViewModel(repository, clock = { 500L }, currentYear = { 2026 }) }

    @Test
    fun `loads the existing profile into the form`() {
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("Sam", viewModel.uiState.value.draft.name)
    }

    @Test
    fun `save keeps the creation time and updates the modified time`() {
        viewModel.updateDraft(viewModel.uiState.value.draft.copy(name = "Sam K"))
        viewModel.save()

        val saved = repository.profile.value!!
        assertEquals("Sam K", saved.displayName)
        assertEquals(100L, saved.createdAtEpochMillis)
        assertEquals(500L, saved.updatedAtEpochMillis)
        assertTrue(viewModel.uiState.value.saved)
    }

    @Test
    fun `invalid input is not saved`() {
        viewModel.updateDraft(viewModel.uiState.value.draft.copy(heightCm = "20"))
        viewModel.save()

        assertEquals(setOf(ProfileError.HEIGHT_OUT_OF_RANGE), viewModel.uiState.value.errors)
        assertEquals(existing, repository.profile.value)
    }
}
