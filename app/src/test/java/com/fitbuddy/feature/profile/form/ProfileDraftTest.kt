package com.fitbuddy.feature.profile.form

import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.validation.ProfileError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileDraftTest {

    private val year = 2026

    @Test
    fun `blank fields become null in the profile`() {
        val profile = ProfileDraft(name = "  ", limitationsNote = " ").toProfile(1, 1)
        assertNull(profile.displayName)
        assertNull(profile.birthYear)
        assertNull(profile.heightCm)
        assertNull(profile.limitationsNote)
    }

    @Test
    fun `values are trimmed and parsed`() {
        val profile = ProfileDraft(name = " Sam ", birthYear = "1990", heightCm = "178").toProfile(1, 2)
        assertEquals("Sam", profile.displayName)
        assertEquals(1990, profile.birthYear)
        assertEquals(178, profile.heightCm)
        assertEquals(1L, profile.createdAtEpochMillis)
        assertEquals(2L, profile.updatedAtEpochMillis)
    }

    @Test
    fun `out of range numbers are reported`() {
        val errors = ProfileDraft(birthYear = "2020", heightCm = "30").validate(year)
        assertEquals(setOf(ProfileError.BIRTH_YEAR_OUT_OF_RANGE, ProfileError.HEIGHT_OUT_OF_RANGE), errors)
    }

    @Test
    fun `an empty draft is valid`() {
        assertTrue(ProfileDraft().validate(year).isEmpty())
    }

    @Test
    fun `round trip through the domain model preserves every answer`() {
        val draft = ProfileDraft(
            name = "Sam",
            birthYear = "1990",
            heightCm = "178",
            experience = ExperienceLevel.INTERMEDIATE,
            goals = setOf(FitnessGoal.GET_STRONGER),
            daysPerWeek = 3,
            sessionMinutes = 45,
            limitationsNote = "Left shoulder",
        )
        assertEquals(draft, ProfileDraft.from(draft.toProfile(1, 1)))
    }
}
