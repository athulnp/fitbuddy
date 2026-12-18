package com.fitbuddy.data.seed

import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.generator.GenerationResult
import com.fitbuddy.domain.generator.GenerationWarning
import com.fitbuddy.domain.generator.GeneratorInput
import com.fitbuddy.domain.generator.WorkoutGenerator
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.planner.WorkoutRules
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the generator against the real bundled catalogue for every combination a user can pick. */
class GeneratorCatalogueTest {

    private val catalogue: List<Exercise> = ExerciseSeed.parse(File("src/main/assets/${ExerciseSeed.ASSET}").readText())
        .exercises.map {
            Exercise(
                it.id, it.name, it.description, it.primaryMuscles, it.secondaryMuscles, it.movementPattern, it.difficulty,
                it.equipment, it.instructions, it.commonMistakes, it.safetyNotes, it.alternatives,
            )
        }
    private val byId = catalogue.associateBy { it.id }
    private val generator = WorkoutGenerator()

    private val gym = WorkoutLocation(1, LocationType.GYM, "Gym", EquipmentCatalog.defaultEquipmentFor(LocationType.GYM))
    private val home = WorkoutLocation(2, LocationType.HOME, "Home", EquipmentCatalog.defaultEquipmentFor(LocationType.HOME))
    private val locations = listOf(gym, home, null)

    private fun inputs() = sequence {
        for (location in locations) for (goal in FitnessGoal.entries) for (experience in ExperienceLevel.entries) for (sessions in 1..7) {
            yield(GeneratorInput(goal, experience, location, sessions, sessionMinutes = 45))
        }
    }

    @Test
    fun `every combination gives a usable plan that respects equipment and rules`() {
        inputs().forEach { input ->
            val result = generator.generate(input, catalogue)
            assertTrue("$input -> $result", result is GenerationResult.Success)
            val plan = (result as GenerationResult.Success).plan
            val available = input.location?.availableEquipmentIds ?: setOf(EquipmentCatalog.BODYWEIGHT)
            plan.days.forEach { day ->
                assertTrue("${day.name} is empty for $input", day.exercises.isNotEmpty())
                assertEquals("duplicate in ${day.name}", day.exercises.size, day.exercises.map { it.exerciseId }.toSet().size)
                day.exercises.forEach { planned ->
                    val exercise = byId.getValue(planned.exerciseId)
                    assertTrue("${exercise.id} needs ${exercise.equipmentIds}", available.containsAll(exercise.equipmentIds))
                    assertTrue(WorkoutRules.validate(planned.targets).isEmpty())
                    assertEquals(null, planned.targets.targetWeightKg)
                }
            }
        }
    }

    @Test
    fun `a full gym fills every slot without back-to-back muscles`() {
        inputs().filter { it.location == gym }.forEach { input ->
            val plan = (generator.generate(input, catalogue) as GenerationResult.Success).plan
            assertTrue("$input: ${plan.warnings}", plan.warnings.none { it is GenerationWarning.MissingMuscles || it is GenerationWarning.Schedule })
        }
    }

    @Test
    fun `bodyweight only explains the gaps it cannot fill`() {
        val plan = (generator.generate(GeneratorInput(FitnessGoal.BUILD_MUSCLE, ExperienceLevel.BEGINNER, null, 3, 45), catalogue) as GenerationResult.Success).plan
        val missing = plan.warnings.filterIsInstance<GenerationWarning.MissingMuscles>().single().muscles
        assertTrue(MuscleGroup.BICEPS in missing)
    }

    @Test
    fun `avoiding pushing and pulling at a bodyweight location still respects the limits`() {
        val input = GeneratorInput(
            FitnessGoal.GENERAL_FITNESS, ExperienceLevel.BEGINNER, null, 3, 45,
            avoidedMovements = setOf(MovementPattern.PUSH, MovementPattern.PULL),
        )
        val result = generator.generate(input, catalogue)
        if (result is GenerationResult.Success) {
            val used = result.plan.days.flatMap { it.exercises }.map { byId.getValue(it.exerciseId).movementPattern }
            assertTrue(used.none { it == MovementPattern.PUSH || it == MovementPattern.PULL })
        }
    }
}
