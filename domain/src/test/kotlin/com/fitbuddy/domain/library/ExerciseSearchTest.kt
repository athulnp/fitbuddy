package com.fitbuddy.domain.library

import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.WorkoutLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseSearchTest {

    private fun exercise(
        id: String,
        name: String,
        primary: Set<MuscleGroup> = setOf(MuscleGroup.CHEST),
        difficulty: Difficulty = Difficulty.BEGINNER,
        equipment: Set<String> = emptySet(),
    ) = Exercise(
        id, name, "", primary, emptySet(), MovementPattern.PUSH, difficulty, equipment,
        listOf("Do it."), emptyList(), emptyList(), emptyList(),
    )

    private val pushUp = exercise("EX1", "Push-up")
    private val bench = exercise("EX2", "Dumbbell bench press", equipment = setOf("dumbbells", "bench"))
    private val squat = exercise("EX3", "Barbell back squat", setOf(MuscleGroup.QUADRICEPS), Difficulty.INTERMEDIATE, setOf("barbell", "weight_plates"))
    private val all = listOf(pushUp, bench, squat)

    private fun ids(filter: ExerciseFilter) = ExerciseSearch.filter(all, filter).map { it.id }

    @Test
    fun `no filter returns everything in order`() {
        assertEquals(listOf("EX1", "EX2", "EX3"), ids(ExerciseFilter()))
    }

    @Test
    fun `the closest names come first`() {
        val rows = listOf(exercise("A", "Chest-supported T-bar row"), exercise("B", "T-bar row, wide grip"), exercise("C", "T-bar row"))
        assertEquals(listOf("C", "B", "A"), ExerciseSearch.filter(rows, ExerciseFilter(query = "t-bar row")).map { it.id })
    }

    @Test
    fun `search ignores case, punctuation and word order`() {
        assertEquals(listOf("EX1"), ids(ExerciseFilter(query = "PUSH UP")))
        assertEquals(listOf("EX2"), ids(ExerciseFilter(query = "press bench")))
        assertEquals(emptyList<String>(), ids(ExerciseFilter(query = "deadlift")))
        assertEquals(listOf("EX1", "EX2", "EX3"), ids(ExerciseFilter(query = "   ")))
    }

    @Test
    fun `muscle filter matches main muscles`() {
        assertEquals(listOf("EX3"), ids(ExerciseFilter(muscles = setOf(MuscleGroup.QUADRICEPS))))
    }

    @Test
    fun `equipment filter treats bodyweight as an equipment option`() {
        assertEquals(listOf("EX1"), ids(ExerciseFilter(equipmentIds = setOf(EquipmentCatalog.BODYWEIGHT))))
        assertEquals(listOf("EX2"), ids(ExerciseFilter(equipmentIds = setOf("bench"))))
    }

    @Test
    fun `location filter requires every piece of equipment`() {
        val home = WorkoutLocation(1, LocationType.HOME, "Home", setOf("dumbbells"))
        assertEquals(listOf("EX1"), ids(ExerciseFilter(location = home)))

        val homeWithBench = home.copy(equipmentIds = setOf("dumbbells", "bench"))
        assertEquals(listOf("EX1", "EX2"), ids(ExerciseFilter(location = homeWithBench)))
    }

    @Test
    fun `filters combine with AND`() {
        val filter = ExerciseFilter(query = "press", difficulties = setOf(Difficulty.BEGINNER), muscles = setOf(MuscleGroup.CHEST))
        assertEquals(listOf("EX2"), ids(filter))
    }

    @Test
    fun `searching a large catalogue stays far under the 200 ms budget`() {
        val big = (1..5_000).map { i -> exercise("X$i", "Exercise number $i press", equipment = setOf("dumbbells")) }
        val filter = ExerciseFilter(query = "number 42 press", muscles = setOf(MuscleGroup.CHEST), equipmentIds = setOf("dumbbells"))
        repeat(3) { ExerciseSearch.filter(big, filter) } // warm up the JIT
        val start = System.nanoTime()
        ExerciseSearch.filter(big, filter)
        val millis = (System.nanoTime() - start) / 1_000_000
        assertTrue("took $millis ms", millis < 200)
    }
}
