package com.fitbuddy.domain.repository

import com.fitbuddy.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface UserProfileRepository {
    /** Emits null until a profile has been created. */
    fun observeProfile(): Flow<UserProfile?>

    suspend fun saveProfile(profile: UserProfile)
}
