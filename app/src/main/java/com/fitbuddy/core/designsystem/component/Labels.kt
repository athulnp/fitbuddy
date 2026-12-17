package com.fitbuddy.core.designsystem.component

import androidx.annotation.StringRes
import com.fitbuddy.R
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.EquipmentCategory
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.SplitType

// Display names for domain enums. The domain stays free of Android resources;
// exhaustive `when`s make a new enum constant a compile error until it gets a label.

@StringRes
fun FitnessGoal.labelRes(): Int = when (this) {
    FitnessGoal.BUILD_MUSCLE -> R.string.goal_build_muscle
    FitnessGoal.LOSE_FAT -> R.string.goal_lose_fat
    FitnessGoal.GET_STRONGER -> R.string.goal_get_stronger
    FitnessGoal.IMPROVE_ENDURANCE -> R.string.goal_improve_endurance
    FitnessGoal.GENERAL_FITNESS -> R.string.goal_general_fitness
    FitnessGoal.MOBILITY -> R.string.goal_mobility
}

@StringRes
fun ExperienceLevel.labelRes(): Int = when (this) {
    ExperienceLevel.BEGINNER -> R.string.experience_beginner
    ExperienceLevel.INTERMEDIATE -> R.string.experience_intermediate
    ExperienceLevel.ADVANCED -> R.string.experience_advanced
}

@StringRes
fun ExperienceLevel.descriptionRes(): Int = when (this) {
    ExperienceLevel.BEGINNER -> R.string.experience_beginner_desc
    ExperienceLevel.INTERMEDIATE -> R.string.experience_intermediate_desc
    ExperienceLevel.ADVANCED -> R.string.experience_advanced_desc
}

@StringRes
fun LocationType.labelRes(): Int = when (this) {
    LocationType.GYM -> R.string.location_gym
    LocationType.HOME -> R.string.location_home
    LocationType.OUTDOOR -> R.string.location_outdoor
    LocationType.CUSTOM -> R.string.location_custom
}

@StringRes
fun EquipmentCategory.labelRes(): Int = when (this) {
    EquipmentCategory.FREE_WEIGHTS -> R.string.category_free_weights
    EquipmentCategory.MACHINES -> R.string.category_machines
    EquipmentCategory.FUNCTIONAL -> R.string.category_functional
    EquipmentCategory.ACCESSORIES -> R.string.category_accessories
    EquipmentCategory.CARDIO -> R.string.category_cardio
    EquipmentCategory.NO_EQUIPMENT -> R.string.category_no_equipment
}

@StringRes
fun MovementPattern.labelRes(): Int = when (this) {
    MovementPattern.PUSH -> R.string.movement_push
    MovementPattern.PULL -> R.string.movement_pull
    MovementPattern.SQUAT -> R.string.movement_squat
    MovementPattern.HINGE -> R.string.movement_hinge
    MovementPattern.LUNGE -> R.string.movement_lunge
    MovementPattern.CARRY -> R.string.movement_carry
    MovementPattern.ROTATION -> R.string.movement_rotation
    MovementPattern.ANTI_ROTATION -> R.string.movement_anti_rotation
    MovementPattern.CARDIO -> R.string.movement_cardio
    MovementPattern.MOBILITY -> R.string.movement_mobility
}

@StringRes
fun MuscleGroup.labelRes(): Int = when (this) {
    MuscleGroup.CHEST -> R.string.muscle_chest
    MuscleGroup.BACK -> R.string.muscle_back
    MuscleGroup.SHOULDERS -> R.string.muscle_shoulders
    MuscleGroup.BICEPS -> R.string.muscle_biceps
    MuscleGroup.TRICEPS -> R.string.muscle_triceps
    MuscleGroup.FOREARMS -> R.string.muscle_forearms
    MuscleGroup.ABS -> R.string.muscle_abs
    MuscleGroup.CORE -> R.string.muscle_core
    MuscleGroup.QUADRICEPS -> R.string.muscle_quadriceps
    MuscleGroup.HAMSTRINGS -> R.string.muscle_hamstrings
    MuscleGroup.GLUTES -> R.string.muscle_glutes
    MuscleGroup.CALVES -> R.string.muscle_calves
    MuscleGroup.FULL_BODY -> R.string.muscle_full_body
}

@StringRes
fun Difficulty.labelRes(): Int = when (this) {
    Difficulty.BEGINNER -> R.string.experience_beginner
    Difficulty.INTERMEDIATE -> R.string.experience_intermediate
    Difficulty.ADVANCED -> R.string.experience_advanced
}

@StringRes
fun SplitType.labelRes(): Int = when (this) {
    SplitType.FULL_BODY -> R.string.split_full_body
    SplitType.PUSH_PULL_LEGS -> R.string.split_push_pull_legs
    SplitType.UPPER_LOWER -> R.string.split_upper_lower
    SplitType.BRO_SPLIT -> R.string.split_bro
    SplitType.AB_SPLIT -> R.string.split_ab
    SplitType.CUSTOM -> R.string.split_custom
}
