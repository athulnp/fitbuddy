package com.fitbuddy.data.seed

import com.fitbuddy.domain.catalog.EquipmentCatalog
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Validates the real bundled asset, so a bad edit fails the build instead of the app. */
class ExerciseSeedTest {

    // Gradle runs unit tests from the module directory.
    private val seed = ExerciseSeed.parse(File("src/main/assets/${ExerciseSeed.ASSET}").readText())
    private val ids = seed.exercises.map { it.id }

    @Test
    fun `asset version matches the version in code`() {
        assertEquals(ExerciseSeed.VERSION, seed.version)
    }

    @Test
    fun `catalogue has over 300 exercises with unique ids and names`() {
        assertTrue(seed.exercises.size >= 300)
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(ids.size, seed.exercises.map { it.name.lowercase() }.toSet().size)
        assertTrue(ids.all { Regex("EX\\d{3}").matches(it) })
    }

    @Test
    fun `every equipment id exists in the equipment catalogue`() {
        val known = EquipmentCatalog.configurable.map { it.id }.toSet()
        seed.exercises.forEach { exercise ->
            assertTrue("${exercise.id} uses unknown equipment ${exercise.equipment}", known.containsAll(exercise.equipment))
        }
    }

    @Test
    fun `alternatives point at other existing exercises`() {
        seed.exercises.forEach { exercise ->
            assertTrue("${exercise.id} has no alternatives", exercise.alternatives.isNotEmpty())
            assertTrue("${exercise.id} lists itself", exercise.id !in exercise.alternatives)
            assertTrue("${exercise.id} has unknown alternatives", ids.containsAll(exercise.alternatives))
        }
    }

    @Test
    fun `instructions are clean text`() {
        val leftovers = Regex("<[^>]+>|&\\w+;|\\u00a0|  |\\b(note|tip)s?:", RegexOption.IGNORE_CASE)
        seed.exercises.forEach { exercise ->
            (exercise.instructions + exercise.commonMistakes + exercise.safetyNotes + exercise.description).forEach { line ->
                assertTrue("${exercise.id}: $line", !leftovers.containsMatchIn(line) && line == line.trim() && line.last() in ".!?)")
            }
        }
    }

    @Test
    fun `every exercise has content to show`() {
        seed.exercises.forEach { exercise ->
            assertTrue(exercise.id, exercise.description.isNotBlank())
            assertTrue(exercise.id, exercise.primaryMuscles.isNotEmpty())
            assertTrue(exercise.id, exercise.instructions.size >= 3)
            assertTrue(exercise.id, exercise.safetyNotes.isNotEmpty())
            assertTrue(exercise.id, (exercise.primaryMuscles intersect exercise.secondaryMuscles).isEmpty())
        }
    }
}
