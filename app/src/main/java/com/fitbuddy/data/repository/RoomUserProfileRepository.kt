package com.fitbuddy.data.repository

import com.fitbuddy.core.database.dao.UserProfileDao
import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.data.mapper.toDomain
import com.fitbuddy.data.mapper.toEntity
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.repository.UserProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomUserProfileRepository(private val dao: UserProfileDao) : UserProfileRepository {

    override fun observeProfile(): Flow<UserProfile?> =
        dao.observeById(UserProfileEntity.SINGLE_PROFILE_ID).map { it?.toDomain() }

    override suspend fun saveProfile(profile: UserProfile) = dao.upsert(profile.toEntity())
}
