package com.fitbuddy.data.mapper

import com.fitbuddy.core.database.entity.EquipmentEntity
import com.fitbuddy.core.database.entity.UserEquipmentEntity
import com.fitbuddy.core.database.entity.WorkoutLocationEntity
import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.WorkoutLocation

fun EquipmentEntity.toDomain() = Equipment(id = id, name = name, category = category)

fun WorkoutLocationEntity.toDomain(equipment: List<UserEquipmentEntity>) = WorkoutLocation(
    id = id,
    type = type,
    name = name,
    equipmentIds = equipment.filter { it.locationId == id }.map { it.equipmentId }.toSet(),
)
