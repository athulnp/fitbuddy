package com.fitbuddy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WeightConversionTest {

    @Test
    fun `kilograms pass through unchanged`() {
        assertEquals(62.5, WeightConversion.toKg(62.5, WeightUnit.KG), 0.0)
        assertEquals(62.5, WeightConversion.fromKg(62.5, WeightUnit.KG), 0.0)
    }

    @Test
    fun `pounds convert using the exact international definition`() {
        assertEquals(45.359237, WeightConversion.toKg(100.0, WeightUnit.LB), 1e-9)
        assertEquals(100.0, WeightConversion.fromKg(45.359237, WeightUnit.LB), 1e-9)
    }

    @Test
    fun `round trip through pounds preserves the stored kilogram value`() {
        val storedKg = 82.5
        val shown = WeightConversion.fromKg(storedKg, WeightUnit.LB)
        assertEquals(storedKg, WeightConversion.toKg(shown, WeightUnit.LB), 1e-9)
    }
}
