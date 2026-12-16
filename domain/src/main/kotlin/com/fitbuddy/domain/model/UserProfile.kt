package com.fitbuddy.domain.model

/**
 * The single local user. Every field except timestamps is optional because
 * onboarding questions can be skipped; consumers must fall back to conservative
 * defaults (for example, treat a missing experience level as beginner).
 */
data class UserProfile(
    val displayName: String? = null,
    val birthYear: Int? = null,
    val heightCm: Int? = null,
    val experience: ExperienceLevel? = null,
    val goals: Set<FitnessGoal> = emptySet(),
    val daysPerWeek: Int? = null,
    val sessionMinutes: Int? = null,
    val avoidedMovements: Set<MovementPattern> = emptySet(),
    val preferredMuscles: Set<MuscleGroup> = emptySet(),
    /** Free text for the user's own reference; never interpreted as medical information. */
    val limitationsNote: String? = null,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)
