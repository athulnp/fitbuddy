package com.fitbuddy.domain.model

import com.fitbuddy.domain.catalog.EquipmentCatalog

data class Equipment(
    val id: String,
    val name: String,
    val category: EquipmentCategory,
)

data class WorkoutLocation(
    val id: Long,
    val type: LocationType,
    val name: String,
    /** Equipment the user configured here; bodyweight is implicit and not stored. */
    val equipmentIds: Set<String>,
) {
    /** Everything usable at this location, including bodyweight. */
    val availableEquipmentIds: Set<String>
        get() = equipmentIds + EquipmentCatalog.BODYWEIGHT
}

/** A location that has not been saved yet (onboarding, add-location dialog). */
data class NewLocation(
    val type: LocationType,
    val name: String,
    val equipmentIds: Set<String>,
)
