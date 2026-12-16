package com.fitbuddy.data.mapper

import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.domain.model.UserProfile

fun UserProfileEntity.toDomain() = UserProfile(
    displayName = displayName,
    createdAtEpochMillis = createdAt,
    updatedAtEpochMillis = updatedAt,
)

fun UserProfile.toEntity() = UserProfileEntity(
    displayName = displayName,
    createdAt = createdAtEpochMillis,
    updatedAt = updatedAtEpochMillis,
)
