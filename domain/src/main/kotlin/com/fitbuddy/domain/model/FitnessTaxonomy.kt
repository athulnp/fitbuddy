package com.fitbuddy.domain.model

// Fixed vocabularies shared by the exercise catalogue, equipment configuration
// and workout generator. Persisted by name, so renaming a constant needs a migration.

enum class MuscleGroup {
    CHEST, BACK, SHOULDERS, BICEPS, TRICEPS, FOREARMS, ABS, CORE,
    QUADRICEPS, HAMSTRINGS, GLUTES, CALVES, FULL_BODY,
}

enum class MovementPattern {
    PUSH, PULL, SQUAT, HINGE, LUNGE, CARRY, ROTATION, ANTI_ROTATION, CARDIO, MOBILITY,
}

enum class LocationType { GYM, HOME, OUTDOOR, CUSTOM }

enum class Difficulty { BEGINNER, INTERMEDIATE, ADVANCED }

/** How a set is counted: repetitions, or seconds for holds and cardio. */
enum class Measure { REPS, SECONDS }

enum class EquipmentCategory { FREE_WEIGHTS, MACHINES, FUNCTIONAL, ACCESSORIES, CARDIO, NO_EQUIPMENT }

enum class ExperienceLevel { BEGINNER, INTERMEDIATE, ADVANCED }

enum class FitnessGoal {
    BUILD_MUSCLE, LOSE_FAT, GET_STRONGER, IMPROVE_ENDURANCE, GENERAL_FITNESS, MOBILITY,
}
