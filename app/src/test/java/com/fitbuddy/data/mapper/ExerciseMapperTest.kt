package com.fitbuddy.data.mapper

import com.fitbuddy.core.database.entity.ExerciseWithLinks
import com.fitbuddy.core.database.entity.MuscleRole
import com.fitbuddy.data.seed.ExerciseSeedItem
import com.fitbuddy.data.seed.alternativeLinks
import com.fitbuddy.data.seed.equipmentLinks
import com.fitbuddy.data.seed.muscleLinks
import com.fitbuddy.data.seed.toEntity
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseMapperTest {

    private val item = ExerciseSeedItem(
        id = "EX004",
        name = "Barbell bench press",
        description = "Press",
        primaryMuscles = setOf(MuscleGroup.CHEST),
        secondaryMuscles = setOf(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
        movementPattern = MovementPattern.PUSH,
        difficulty = Difficulty.INTERMEDIATE,
        equipment = setOf("barbell", "bench"),
        instructions = listOf("Lie down, eyes under the bar.", "Lower", "Press"),
        alternatives = listOf("EX003", "EX006", "EX001"),
    )

    @Test
    fun `seed item becomes one row per link with roles and positions`() {
        assertEquals(
            listOf(MuscleRole.PRIMARY, MuscleRole.SECONDARY, MuscleRole.SECONDARY),
            item.muscleLinks().map { it.role },
        )
        assertEquals(setOf("barbell", "bench"), item.equipmentLinks().map { it.equipmentId }.toSet())
        assertEquals(listOf(0, 1, 2), item.alternativeLinks().map { it.position })
    }

    @Test
    fun `links read back in any order give the original exercise`() {
        // Room returns relation rows in no guaranteed order.
        val row = ExerciseWithLinks(
            exercise = item.toEntity(),
            muscles = item.muscleLinks().reversed(),
            equipment = item.equipmentLinks().reversed(),
            alternatives = item.alternativeLinks().reversed(),
        )

        val exercise = row.toDomain()
        assertEquals(item.primaryMuscles, exercise.primaryMuscles)
        assertEquals(item.secondaryMuscles, exercise.secondaryMuscles)
        assertEquals(item.equipment, exercise.equipmentIds)
        assertEquals(listOf("EX003", "EX006", "EX001"), exercise.alternativeIds)
        assertEquals(item.instructions, exercise.instructions)
    }
}
