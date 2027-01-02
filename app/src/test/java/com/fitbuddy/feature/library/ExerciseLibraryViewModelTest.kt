package com.fitbuddy.feature.library

import androidx.compose.runtime.snapshots.Snapshot
import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.testing.FakeExerciseRepository
import com.fitbuddy.testing.FakeLocationRepository
import com.fitbuddy.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ExerciseLibraryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun exercise(id: String, name: String, equipment: Set<String> = emptySet(), muscle: MuscleGroup = MuscleGroup.CHEST) =
        Exercise(id, name, "", setOf(muscle), emptySet(), MovementPattern.PUSH, Difficulty.BEGINNER, equipment,
            listOf("Step"), emptyList(), emptyList(), emptyList())

    private val exercises = FakeExerciseRepository(
        listOf(
            exercise("EX1", "Push-up"),
            exercise("EX2", "Dumbbell bench press", setOf("dumbbells", "bench")),
            exercise("EX3", "Goblet squat", setOf("dumbbells"), MuscleGroup.QUADRICEPS),
        ),
    )
    private val locations = FakeLocationRepository().apply {
        this.locations.value = listOf(WorkoutLocation(7, LocationType.HOME, "Home", setOf("dumbbells")))
    }
    private val viewModel by lazy { ExerciseLibraryViewModel(exercises, locations, { videoIds }) }
    private var videoIds = setOf("EX1", "EX2", "EX3")

    private fun runWithState(block: suspend () -> Unit) = runTest {
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        block()
        collector.cancel()
    }

    private suspend fun resultIds() = viewModel.uiState.first { !it.isLoading }.results.map { it.id }

    @Test
    fun `loads everything with only used equipment offered as filters`() = runWithState {
        val state = viewModel.uiState.first { !it.isLoading }
        assertEquals(listOf("EX1", "EX2", "EX3"), state.results.map { it.id })
        assertEquals(listOf("dumbbells", "bench", EquipmentCatalog.BODYWEIGHT), state.equipmentOptions.map { it.id })
    }

    @Test
    fun `query and filters narrow the results and clear resets them`() = runWithState {
        viewModel.onQueryChange("squat")
        Snapshot.sendApplyNotifications() // The Compose frame clock does this in the app.
        assertEquals(listOf("EX3"), viewModel.uiState.first { it.results.size == 1 }.results.map { it.id })

        viewModel.onQueryChange("")
        Snapshot.sendApplyNotifications()
        viewModel.toggleLocation(7)
        assertEquals(listOf("EX1", "EX3"), viewModel.uiState.first { it.filters.locationId == 7L }.results.map { it.id })

        viewModel.toggleMuscle(MuscleGroup.CHEST)
        assertEquals(listOf("EX1"), viewModel.uiState.first { it.filters.muscles.isNotEmpty() }.results.map { it.id })

        viewModel.clearFilters()
        assertEquals(listOf("EX1", "EX2", "EX3"), viewModel.uiState.first { it.filters == LibraryFilters() }.results.map { it.id })
    }

    @Test
    fun `lists exercises with a video first and the others after them`() = runWithState {
        videoIds = setOf("EX2")
        assertEquals(listOf("EX2", "EX1", "EX3"), resultIds())
    }

    @Test
    fun `a muscle lists its own exercises and, apart, those it helps with`() = runTest {
        val dip = exercise("EX4", "Dip", muscle = MuscleGroup.TRICEPS).copy(secondaryMuscles = setOf(MuscleGroup.CHEST))
        val repository = FakeExerciseRepository(exercises.observeExercises().first() + dip)
        val model = ExerciseLibraryViewModel(repository, locations, { videoIds }, initialMuscle = MuscleGroup.CHEST)
        val collector = backgroundScope.launch { model.uiState.collect {} }

        val chest = model.uiState.first { !it.isLoading }
        assertEquals(listOf("EX1", "EX2"), chest.results.map { it.id })
        assertEquals(listOf("EX4"), chest.alsoWorks.map { it.id })

        model.clearMuscles()
        val all = model.uiState.first { it.filters.muscles.isEmpty() }
        assertEquals(4, all.results.size)
        assertEquals(emptyList<Exercise>(), all.alsoWorks)
        collector.cancel()
    }

    @Test
    fun `adding equipment to the selected location updates results live`() = runWithState {
        viewModel.toggleLocation(7)
        assertEquals(listOf("EX1", "EX3"), viewModel.uiState.first { it.filters.locationId == 7L }.results.map { it.id })

        locations.setEquipmentAvailable(7, "bench", available = true)
        assertEquals(listOf("EX1", "EX2", "EX3"), viewModel.uiState.first { it.results.size == 3 }.results.map { it.id })
    }

    @Test
    fun `a deleted location stops filtering`() = runWithState {
        viewModel.toggleLocation(7)
        viewModel.uiState.first { it.filters.locationId == 7L }

        locations.deleteLocation(7)
        val state = viewModel.uiState.first { it.locations.isEmpty() }
        assertNull(state.filters.locationId)
        assertEquals(3, state.results.size)
        assertFalse(resultIds().isEmpty())
    }

    @Test
    fun `long queries are capped`() {
        viewModel.onQueryChange("x".repeat(200))
        assertEquals(ExerciseLibraryViewModel.MAX_QUERY, viewModel.query.length)
    }
}
