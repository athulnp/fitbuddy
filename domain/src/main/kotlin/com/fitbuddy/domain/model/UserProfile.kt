package com.fitbuddy.domain.model

/** The single local user. Expanded with goals, experience and body data in Milestone 2. */
data class UserProfile(
    val displayName: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)
