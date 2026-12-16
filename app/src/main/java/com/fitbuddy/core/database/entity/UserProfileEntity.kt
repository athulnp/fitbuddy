package com.fitbuddy.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Long = SINGLE_PROFILE_ID,
    @ColumnInfo(name = "display_name") val displayName: String?,
    @ColumnInfo(name = "birth_year") val birthYear: Int?,
    @ColumnInfo(name = "height_cm") val heightCm: Int?,
    val experience: ExperienceLevel?,
    @ColumnInfo(name = "days_per_week") val daysPerWeek: Int?,
    @ColumnInfo(name = "session_minutes") val sessionMinutes: Int?,
    @ColumnInfo(name = "avoided_movements") val avoidedMovements: Set<MovementPattern>,
    @ColumnInfo(name = "preferred_muscles") val preferredMuscles: Set<MuscleGroup>,
    @ColumnInfo(name = "limitations_note") val limitationsNote: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
) {
    companion object {
        /** The MVP has exactly one local user; a fixed key keeps upserts idempotent. */
        const val SINGLE_PROFILE_ID = 1L
    }
}
