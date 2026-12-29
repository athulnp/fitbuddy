package com.fitbuddy.domain.catalog

import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.EquipmentCategory
import com.fitbuddy.domain.model.EquipmentCategory.ACCESSORIES
import com.fitbuddy.domain.model.EquipmentCategory.CARDIO
import com.fitbuddy.domain.model.EquipmentCategory.FREE_WEIGHTS
import com.fitbuddy.domain.model.EquipmentCategory.FUNCTIONAL
import com.fitbuddy.domain.model.EquipmentCategory.MACHINES
import com.fitbuddy.domain.model.EquipmentCategory.NO_EQUIPMENT
import com.fitbuddy.domain.model.LocationType

/**
 * Master equipment list, seeded into the database. IDs are stable and appear in
 * backups and shared workouts, so never rename one; add new IDs and bump [VERSION].
 * [VERSION] also covers the fitness goal rows seeded alongside it.
 */
object EquipmentCatalog {
    const val VERSION = 2

    const val BODYWEIGHT = "bodyweight"

    val all: List<Equipment> = listOf(
        Equipment("dumbbells", "Dumbbells", FREE_WEIGHTS),
        Equipment("barbell", "Barbell", FREE_WEIGHTS),
        Equipment("weight_plates", "Weight plates", FREE_WEIGHTS),
        Equipment("kettlebells", "Kettlebells", FREE_WEIGHTS),
        Equipment("ez_bar", "EZ curl bar", FREE_WEIGHTS),
        Equipment("chest_press_machine", "Chest press machine", MACHINES),
        Equipment("shoulder_press_machine", "Shoulder press machine", MACHINES),
        Equipment("leg_press_machine", "Leg press machine", MACHINES),
        Equipment("lat_pulldown_machine", "Lat pulldown machine", MACHINES),
        Equipment("cable_machine", "Cable machine", MACHINES),
        Equipment("smith_machine", "Smith machine", MACHINES),
        Equipment("row_machine", "Seated row machine", MACHINES),
        Equipment("t_bar_row", "T-bar row", MACHINES),
        Equipment("pec_deck_machine", "Pec deck", MACHINES),
        Equipment("lateral_raise_machine", "Lateral raise machine", MACHINES),
        Equipment("biceps_curl_machine", "Biceps curl machine", MACHINES),
        Equipment("triceps_machine", "Triceps machine", MACHINES),
        Equipment("leg_extension_machine", "Leg extension machine", MACHINES),
        Equipment("leg_curl_machine", "Leg curl machine", MACHINES),
        Equipment("hack_squat_machine", "Hack squat machine", MACHINES),
        Equipment("hip_machine", "Hip abduction/adduction machine", MACHINES),
        Equipment("calf_raise_machine", "Calf raise machine", MACHINES),
        Equipment("resistance_bands", "Resistance bands", FUNCTIONAL),
        Equipment("medicine_ball", "Medicine ball", FUNCTIONAL),
        Equipment("battle_ropes", "Battle ropes", FUNCTIONAL),
        Equipment("stability_ball", "Stability ball", FUNCTIONAL),
        Equipment("bosu_ball", "Bosu ball", FUNCTIONAL),
        Equipment("bench", "Bench", ACCESSORIES),
        Equipment("preacher_bench", "Preacher curl bench", ACCESSORIES),
        Equipment("back_extension_bench", "Back extension bench", ACCESSORIES),
        Equipment("pull_up_bar", "Pull-up bar", ACCESSORIES),
        Equipment("dip_bars", "Dip bars", ACCESSORIES),
        Equipment("yoga_mat", "Yoga mat", ACCESSORIES),
        Equipment("skipping_rope", "Skipping rope", ACCESSORIES),
        Equipment("treadmill", "Treadmill", CARDIO),
        Equipment("exercise_bike", "Exercise bike", CARDIO),
        Equipment("rowing_machine", "Rowing machine", CARDIO),
        Equipment(BODYWEIGHT, "Bodyweight", NO_EQUIPMENT),
    )

    /** Added in version 2. A gym that had everything before gets these too when the app updates. */
    val addedInVersion2: Set<String> = setOf(
        "ez_bar", "row_machine", "t_bar_row", "pec_deck_machine", "lateral_raise_machine", "biceps_curl_machine", "triceps_machine",
        "leg_extension_machine", "leg_curl_machine", "hack_squat_machine", "hip_machine", "calf_raise_machine", "stability_ball",
        "bosu_ball", "preacher_bench", "back_extension_bench",
    )

    /** Equipment the user can toggle; bodyweight is always available. */
    val configurable: List<Equipment> = all.filter { it.category != NO_EQUIPMENT }

    /**
     * Starting selection when a location is added. Only a suggestion: the user
     * reviews it before saving, and home starts minimal rather than assuming gear.
     */
    fun defaultEquipmentFor(type: LocationType): Set<String> = when (type) {
        LocationType.GYM -> configurable.map { it.id }.toSet()
        LocationType.HOME -> setOf("dumbbells", "resistance_bands", "yoga_mat")
        LocationType.OUTDOOR, LocationType.CUSTOM -> emptySet()
    }

    fun byCategory(): Map<EquipmentCategory, List<Equipment>> = configurable.groupBy { it.category }
}
