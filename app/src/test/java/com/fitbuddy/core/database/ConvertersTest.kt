package com.fitbuddy.core.database

import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {

    private val converters = Converters()

    @Test
    fun `enum sets round trip`() {
        val movements = setOf(MovementPattern.HINGE, MovementPattern.PUSH)
        assertEquals(movements, converters.stringToMovements(converters.movementsToString(movements)))
        val muscles = setOf(MuscleGroup.CORE)
        assertEquals(muscles, converters.stringToMuscles(converters.musclesToString(muscles)))
    }

    @Test
    fun `empty set is stored as an empty string and read back empty`() {
        assertEquals("", converters.movementsToString(emptySet()))
        assertEquals(emptySet<MovementPattern>(), converters.stringToMovements(""))
    }

    @Test
    fun `unknown names are ignored instead of crashing`() {
        assertEquals(setOf(MovementPattern.PULL), converters.stringToMovements("PULL,TELEPORT"))
    }

    @Test
    fun `text lists keep commas and order, id sets drop blanks`() {
        val steps = listOf("Stand tall, feet apart.", "Lower, then press.")
        assertEquals(steps, converters.stringToTextList(converters.textListToString(steps)))
        assertEquals(emptyList<String>(), converters.stringToTextList(converters.textListToString(emptyList())))
        assertEquals(setOf("bench", "dumbbells"), converters.stringToIds(converters.idsToString(setOf("dumbbells", "bench"))))
        assertEquals(emptySet<String>(), converters.stringToIds(""))
    }
}
