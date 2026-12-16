package com.fitbuddy.domain.validation

import com.fitbuddy.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidationTest {

    private val year = 2026
    private val empty = UserProfile(createdAtEpochMillis = 0, updatedAtEpochMillis = 0)

    @Test
    fun `a profile with every optional field skipped is valid`() {
        assertTrue(ProfileRules.validate(empty, year).isEmpty())
    }

    @Test
    fun `boundary values are accepted`() {
        val profile = empty.copy(
            displayName = "a".repeat(ProfileRules.MAX_NAME_LENGTH),
            birthYear = year - ProfileRules.MIN_AGE,
            heightCm = 250,
            daysPerWeek = 7,
            sessionMinutes = 10,
        )
        assertTrue(ProfileRules.validate(profile, year).isEmpty())
    }

    @Test
    fun `each out of range field reports its own error`() {
        val profile = empty.copy(
            displayName = "a".repeat(ProfileRules.MAX_NAME_LENGTH + 1),
            birthYear = year - 5,
            heightCm = 99,
            daysPerWeek = 0,
            sessionMinutes = 181,
            limitationsNote = "x".repeat(ProfileRules.MAX_NOTE_LENGTH + 1),
        )
        assertEquals(ProfileError.entries.toSet(), ProfileRules.validate(profile, year))
    }

    @Test
    fun `birth year more than the maximum age ago is rejected`() {
        val profile = empty.copy(birthYear = year - ProfileRules.MAX_AGE - 1)
        assertEquals(setOf(ProfileError.BIRTH_YEAR_OUT_OF_RANGE), ProfileRules.validate(profile, year))
    }
}
