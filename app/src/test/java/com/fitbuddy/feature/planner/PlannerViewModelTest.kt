package com.fitbuddy.feature.planner

import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.planner.ScheduleWarning
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.testing.FakeExerciseRepository
import com.fitbuddy.testing.FakeLocationRepository
import com.fitbuddy.testing.FakePreferencesRepository
import com.fitbuddy.testing.FakeProfileRepository
import com.fitbuddy.testing.FakeWorkoutPlanRepository
import com.fitbuddy.testing.MainDispatcherRule
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlannerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun exercise(id: String, muscle: MuscleGroup, equipment: Set<String> = emptySet()) = Exercise(
        id, id, "", setOf(muscle), emptySet(), MovementPattern.PUSH, Difficulty.BEGINNER, equipment,
        listOf("Step"), emptyList(), emptyList(), emptyList(),
    )

    private val plans = FakeWorkoutPlanRepository()
    private val exercises = FakeExerciseRepository(
        listOf(exercise("PUSHUP", MuscleGroup.CHEST), exercise("BENCH", MuscleGroup.CHEST, setOf("barbell")), exercise("ROW", MuscleGroup.BACK)),
    )
    private val locations = FakeLocationRepository().apply {
        this.locations.value = listOf(WorkoutLocation(5, LocationType.HOME, "Home", emptySet()))
    }

    private suspend fun planWithExercises(): Long {
        val planId = plans.createPlan("Plan", SplitType.FULL_BODY, locationId = 5)
        val dayId = plans.plans.value.first().days.first().id
        listOf("PUSHUP", "BENCH", "ROW").forEach { plans.addExercise(dayId, it, WorkoutRules.defaultTargets) }
        return planId
    }

    private fun dayViewModel(dayId: Long) =
        WorkoutDayViewModel(dayId, plans, exercises, locations, FakePreferencesRepository())

    @Test
    fun `day editor reorders, removes and flags exercises the location cannot support`() = runTest {
        planWithExercises()
        val day = plans.plans.value.first().days.first()
        val viewModel = dayViewModel(day.id)
        backgroundScope.launch { viewModel.uiState.collect {} }

        val loaded = viewModel.uiState.first { !it.isLoading }
        assertEquals(listOf("BENCH"), loaded.unavailable)
        assertEquals(setOf(MuscleGroup.CHEST, MuscleGroup.BACK), loaded.muscles)

        viewModel.move(day.exercises.last().id, -1)
        assertEquals(listOf("PUSHUP", "ROW", "BENCH"), plans.plans.value.first().days.first().exercises.map { it.exerciseId })

        viewModel.remove(day.exercises[1].id)
        assertEquals(listOf("PUSHUP", "ROW"), plans.plans.value.first().days.first().exercises.map { it.exerciseId })
        assertTrue(viewModel.uiState.first { it.rows.size == 2 }.unavailable.isEmpty())
    }

    @Test
    fun `invalid targets are rejected and valid ones saved`() = runTest {
        planWithExercises()
        val day = plans.plans.value.first().days.first()
        val viewModel = dayViewModel(day.id)
        val plannedId = day.exercises.first().id

        assertFalse(viewModel.updateTargets(plannedId, WorkoutRules.defaultTargets.copy(repsMin = 15, repsMax = 10)))
        assertTrue(viewModel.updateTargets(plannedId, WorkoutRules.defaultTargets.copy(sets = 5, targetWeightKg = 40.0)))
        val saved = plans.plans.value.first().days.first().exercises.first().targets
        assertEquals(5, saved.sets)
        assertEquals(40.0, saved.targetWeightKg!!, 0.0)
    }

    @Test
    fun `plan editor moves days and stops adding at the limit`() = runTest {
        val planId = plans.createPlan("PPL", SplitType.PUSH_PULL_LEGS, locationId = null)
        val viewModel = PlanEditorViewModel(planId, plans, exercises, locations)
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading }
        assertEquals("PPL", viewModel.name)

        val legs = plans.plans.value.first().days.last()
        viewModel.moveDay(legs.id, -1)
        assertEquals(listOf("Push", "Legs", "Pull"), plans.plans.value.first().days.map { it.name })

        repeat(10) {
            viewModel.addDay { "Day $it" }
            viewModel.uiState.first { state -> state.days.size == plans.plans.value.first().days.size }
        }
        assertEquals(WorkoutRules.MAX_DAYS_PER_PLAN, plans.plans.value.first().days.size)
    }

    @Test
    fun `schedule shows assignments and back-to-back warnings`() = runTest {
        planWithExercises()
        val dayId = plans.plans.value.first().days.first().id
        val viewModel = ScheduleViewModel(plans, exercises, FakeProfileRepository())
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.assign(DayOfWeek.MONDAY, dayId)
        viewModel.assign(DayOfWeek.TUESDAY, dayId)
        val state = viewModel.uiState.first { it.assignments.size == 2 }
        assertEquals("Full body", state.assignments.getValue(DayOfWeek.MONDAY).dayName)
        assertTrue(state.warnings.single() is ScheduleWarning.SameMusclesBackToBack)

        viewModel.assign(DayOfWeek.TUESDAY, null)
        assertTrue(viewModel.uiState.first { it.assignments.size == 1 }.warnings.isEmpty())
    }
}
