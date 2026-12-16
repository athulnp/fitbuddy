package com.fitbuddy.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fitbuddy.domain.model.LocationType

@Entity(tableName = "workout_location", indices = [Index("type")])
data class WorkoutLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: LocationType,
    val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** Equipment available at a location (many-to-many). Bodyweight is implicit and never stored. */
@Entity(
    tableName = "user_equipment",
    primaryKeys = ["location_id", "equipment_id"],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutLocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EquipmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["equipment_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("equipment_id")],
)
data class UserEquipmentEntity(
    @ColumnInfo(name = "location_id") val locationId: Long,
    @ColumnInfo(name = "equipment_id") val equipmentId: String,
)
