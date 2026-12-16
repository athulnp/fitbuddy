package com.fitbuddy.data.mapper

import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.UserProfile

fun UserProfileEntity.toDomain(goalIds: Collection<String>) = UserProfile(
    displayName = displayName,
    birthYear = birthYear,
    heightCm = heightCm,
    experience = experience,
    goals = goalIds.mapNotNull { id -> FitnessGoal.entries.firstOrNull { it.name == id } }.toSet(),
    daysPerWeek = daysPerWeek,
    sessionMinutes = sessionMinutes,
    avoidedMovements = avoidedMovements,
    preferredMuscles = preferredMuscles,
    limitationsNote = limitationsNote,
    createdAtEpochMillis = createdAt,
    updatedAtEpochMillis = updatedAt,
)

fun UserProfile.toEntity() = UserProfileEntity(
    displayName = displayName,
    birthYear = birthYear,
    heightCm = heightCm,
    experience = experience,
    daysPerWeek = daysPerWeek,
    sessionMinutes = sessionMinutes,
    avoidedMovements = avoidedMovements,
    preferredMuscles = preferredMuscles,
    limitationsNote = limitationsNote,
    createdAt = createdAtEpochMillis,
    updatedAt = updatedAtEpochMillis,
)
