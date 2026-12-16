package com.fitbuddy.domain.model

enum class WeightUnit { KG, LB }

/**
 * Weights are stored in kilograms; conversion happens only at the UI edge so
 * history stays comparable when the user switches units.
 */
object WeightConversion {
    const val KG_PER_LB = 0.45359237

    fun toKg(value: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> value
        WeightUnit.LB -> value * KG_PER_LB
    }

    fun fromKg(kg: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> kg
        WeightUnit.LB -> kg / KG_PER_LB
    }
}
