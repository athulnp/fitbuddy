package com.fitbuddy.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fitbuddy.domain.model.EquipmentCategory

/** Seeded reference data; [id] is the stable catalogue ID. */
@Entity(tableName = "equipment")
data class EquipmentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: EquipmentCategory,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
)

/** Seeded from the FitnessGoal enum; [id] is the enum name. */
@Entity(tableName = "fitness_goal")
data class FitnessGoalEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
)

@Entity(
    tableName = "user_fitness_goal",
    primaryKeys = ["profile_id", "goal_id"],
    foreignKeys = [
        ForeignKey(
            entity = UserProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FitnessGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("goal_id")],
)
data class UserFitnessGoalEntity(
    @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "goal_id") val goalId: String,
)

/** Tracks which version of each seeded catalogue is in the database. */
@Entity(tableName = "seed_metadata")
data class SeedMetadataEntity(
    @PrimaryKey val key: String,
    val version: Int,
)
