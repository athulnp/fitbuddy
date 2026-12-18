package com.fitbuddy.feature.generator

import com.fitbuddy.domain.generator.GenerationNote
import com.fitbuddy.domain.generator.GenerationResult
import com.fitbuddy.domain.generator.WorkoutGenerator
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.testing.FakeExerciseRepository
import com.fitbuddy.testing.FakeLocationRepository
import com.fitbuddy.testing.FakeProfileRepository
import com.fitbuddy.testing.FakeWorkoutPlanRepository
import com.fitbuddy.testing.MainDispatcherRule
import java.time.DayOfWeek
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GeneratorViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun exercise(id: String, muscle: MuscleGroup, pattern: MovementPattern) = Exercise(
        id, id, "", setOf(muscle), emptySet(), pattern, Difficulty.BEGINNER, emptySet(),
        listOf("Step"), emptyList(), emptyList(), emptyList(),
    )

    private val exercises = FakeExerciseRepository(
        listOf(
            MuscleGroup.QUADRICEPS to MovementPattern.SQUAT, MuscleGroup.QUADRICEPS to MovementPattern.LUNGE,
            MuscleGroup.HAMSTRINGS to MovementPattern.HINGE, MuscleGroup.CHEST to MovementPattern.PUSH,
            MuscleGroup.BACK to MovementPattern.PULL, MuscleGroup.SHOULDERS to MovementPattern.PUSH,
            MuscleGroup.BICEPS to MovementPattern.PULL, MuscleGroup.CORE to MovementPattern.ANTI_ROTATION,
        ).flatMapIndexed { index, (muscle, pattern) -> listOf(exercise("A$index", muscle, pattern), exercise("B$index", muscle, pattern)) },
    )
    private val plans = FakeWorkoutPlanRepository()
    private val locations = FakeLocationRepository().apply {
        locations.value = listOf(WorkoutLocation(7, LocationType.HOME, "Flat", emptySet()))
    }
    private val profile = FakeProfileRepository(
        UserProfile(
            experience = ExperienceLevel.BEGINNER,
            goals = setOf(FitnessGoal.LOSE_FAT, FitnessGoal.BUILD_MUSCLE),
            daysPerWeek = 2,
            sessionMinutes = 40,
            createdAtEpochMillis = 0,
            updatedAtEpochMillis = 0,
        ),
    )

    private fun viewModel() = GeneratorViewModel(plans, exercises, locations, profile, WorkoutGenerator(), dispatcher)

    private fun GeneratorViewModel.plan() = (uiState.value.result as GenerationResult.Success).plan

    @Test
    fun `form starts from the profile and editing it clears a stale result`() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        val form = viewModel.uiState.first { it.form != null }.form!!
        assertEquals(FitnessGoal.BUILD_MUSCLE, form.goal)
        assertEquals(2, form.sessionsPerWeek)
        assertEquals(40, form.sessionMinutes)
        assertEquals(7L, form.locationId)

        viewModel.generate()
        assertTrue(viewModel.uiState.value.result is GenerationResult.Success)
        viewModel.updateForm { it.copy(sessionsPerWeek = 9) }
        assertNull(viewModel.uiState.value.result)
        assertEquals(7, viewModel.uiState.value.form!!.sessionsPerWeek)
    }

    @Test
    fun `excluding an exercise regenerates without it until cleared`() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.form != null }

        viewModel.generate()
        val first = viewModel.plan().days.first().exercises.first().exerciseId
        viewModel.exclude(first)
        assertTrue(viewModel.plan().days.flatMap { it.exercises }.none { it.exerciseId == first })
        assertTrue(viewModel.plan().notes.contains(GenerationNote.ExcludedExercises(1)))

        viewModel.clearExcluded()
        assertEquals(first, viewModel.plan().days.first().exercises.first().exerciseId)
    }

    @Test
    fun `saving stores the plan and only fills the schedule when there was none`() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.form != null }
        viewModel.generate()
        assertTrue(viewModel.uiState.value.applySchedule)

        var savedId: Long? = null
        viewModel.save("Build muscle plan") { savedId = it }
        val saved = plans.plans.value.single()
        assertEquals(saved.id, savedId)
        assertEquals("Build muscle plan", saved.name)
        assertEquals(7L, saved.locationId)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), plans.schedule.value.keys)

        // With a schedule in place, the default is to leave it alone.
        val existing = plans.schedule.value
        val second = viewModel()
        backgroundScope.launch { second.uiState.collect {} }
        second.uiState.first { it.form != null && it.hasSchedule }
        second.generate()
        second.save("Another") {}
        assertEquals(2, plans.plans.value.size)
        assertEquals(existing, plans.schedule.value)
    }
}
