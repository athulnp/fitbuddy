package com.fitbuddy.domain.model

data class UserPreferences(
    val weightUnit: WeightUnit = WeightUnit.KG,
    val onboardingCompleted: Boolean = false,
)
