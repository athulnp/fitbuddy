package com.fitbuddy.feature.profile.form

import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.validation.ProfileError
import com.fitbuddy.domain.validation.ProfileRules

/**
 * Editable form state shared by onboarding and Edit profile. Numeric fields are
 * kept as raw text so the user can type freely; they are parsed on validation.
 */
data class ProfileDraft(
    val name: String = "",
    val birthYear: String = "",
    val heightCm: String = "",
    val experience: ExperienceLevel? = null,
    val goals: Set<FitnessGoal> = emptySet(),
    val daysPerWeek: Int? = null,
    val sessionMinutes: Int? = null,
    val avoidedMovements: Set<MovementPattern> = emptySet(),
    val preferredMuscles: Set<MuscleGroup> = emptySet(),
    val limitationsNote: String = "",
) {
    /** Returns all errors, including unparseable numbers, using the domain rules. */
    fun validate(currentYear: Int): Set<ProfileError> = buildSet {
        if (birthYear.isNotBlank() && birthYear.trim().toIntOrNull() == null) add(ProfileError.BIRTH_YEAR_OUT_OF_RANGE)
        if (heightCm.isNotBlank() && heightCm.trim().toIntOrNull() == null) add(ProfileError.HEIGHT_OUT_OF_RANGE)
        addAll(ProfileRules.validate(toProfile(createdAt = 0, updatedAt = 0), currentYear))
    }

    /** Converts to the domain model. Call only after [validate] returns no errors. */
    fun toProfile(createdAt: Long, updatedAt: Long) = UserProfile(
        displayName = name.trim().ifEmpty { null },
        birthYear = birthYear.trim().toIntOrNull(),
        heightCm = heightCm.trim().toIntOrNull(),
        experience = experience,
        goals = goals,
        daysPerWeek = daysPerWeek,
        sessionMinutes = sessionMinutes,
        avoidedMovements = avoidedMovements,
        preferredMuscles = preferredMuscles,
        limitationsNote = limitationsNote.trim().ifEmpty { null },
        createdAtEpochMillis = createdAt,
        updatedAtEpochMillis = updatedAt,
    )

    companion object {
        val SESSION_MINUTE_OPTIONS = listOf(20, 30, 45, 60, 75, 90)

        fun from(profile: UserProfile) = ProfileDraft(
            name = profile.displayName.orEmpty(),
            birthYear = profile.birthYear?.toString().orEmpty(),
            heightCm = profile.heightCm?.toString().orEmpty(),
            experience = profile.experience,
            goals = profile.goals,
            daysPerWeek = profile.daysPerWeek,
            sessionMinutes = profile.sessionMinutes,
            avoidedMovements = profile.avoidedMovements,
            preferredMuscles = profile.preferredMuscles,
            limitationsNote = profile.limitationsNote.orEmpty(),
        )
    }
}

/** Toggles membership; used by every multi-select field. */
fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item
