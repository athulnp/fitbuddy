package com.fitbuddy.domain.repository

import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.UserProfile

interface SetupRepository {
    /**
     * Saves the onboarding result atomically, replacing any previous locations,
     * then marks onboarding complete. Safe to call again if interrupted.
     */
    suspend fun completeSetup(profile: UserProfile, locations: List<NewLocation>)
}
