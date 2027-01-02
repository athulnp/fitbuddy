package com.fitbuddy.feature.progress

import com.fitbuddy.core.database.entity.HistorySetRow
import com.fitbuddy.data.repository.RoomHistoryRepository
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.SessionStats
import com.fitbuddy.testing.FakeExerciseRepository
import com.fitbuddy.testing.FakeHistoryRepository
import com.fitbuddy.testing.FakeMeasurementRepository
import com.fitbuddy.testing.FakePreferencesRepository
import com.fitbuddy.testing.MainDispatcherRule
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProgressViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val utc = ZoneOffset.UTC
    private fun at(date: String) = LocalDate.parse(date).atTime(18, 0).toInstant(utc).toEpochMilli()
    private val clock = Clock(now = { at("2026-12-18") }, zone = { utc })

    private val history = FakeHistoryRepository().apply {
        sessions.value = listOf(
            SessionStats(3, at("2026-12-17"), 50 * 60_000, "Push", 12, 4, 2_000.0),
            SessionStats(2, at("2026-12-15"), 40 * 60_000, "Pull", 10, 4, 1_500.0),
            SessionStats(1, at("2026-12-09"), 45 * 60_000, "Legs", 9, 3, 3_000.0),
        )
    }
    private val measurements = FakeMeasurementRepository()

    @Test
    fun `overview summarises this week, last week, the calendar and a chosen day`() = runTest {
        val viewModel = ProgressViewModel(history, measurements, FakeExerciseRepository(), FakePreferencesRepository(), clock)
        backgroundScope.launch { viewModel.uiState.collect {} }
        val state = viewModel.uiState.first { !it.isLoading }

        assertEquals(2, state.thisWeek.workouts)
        assertEquals(22, state.thisWeek.sets)
        assertEquals(1, state.lastWeek.workouts)
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 1, 2), state.weeks.map { it.workouts })
        assertEquals(YearMonth.of(2026, 12), state.month)
        assertEquals(setOf("2026-12-09", "2026-12-15", "2026-12-17").map(LocalDate::parse).toSet(), state.workoutDays)

        viewModel.selectDay(LocalDate.parse("2026-12-15"))
        assertEquals(listOf(2L), viewModel.uiState.first { it.selectedDay != null }.selectedDaySessions.map { it.sessionId })
        viewModel.selectDay(LocalDate.parse("2026-12-15"))
        assertNull(viewModel.uiState.first { it.selectedDay == null }.selectedDay)

        viewModel.showMonth(-1)
        val november = viewModel.uiState.first { it.month == YearMonth.of(2026, 11) }
        assertTrue(november.workoutDays.isEmpty())
        assertEquals(0, november.monthSummary.workouts)
    }

    @Test
    fun `measurements reject implausible values and store body weight in kg`() = runTest {
        val preferences = FakePreferencesRepository().apply { setWeightUnit(WeightUnit.LB) }
        val viewModel = MeasurementsViewModel(measurements, preferences, MeasurementType.BODY_WEIGHT, clock)
        backgroundScope.launch { viewModel.uiState.collect {} }

        assertFalse(viewModel.add(5.0))
        assertTrue(viewModel.add(72.5))
        val saved = measurements.entries.value.single()
        assertEquals(72.5, saved.value, 0.0)
        assertEquals(clock.now(), saved.measuredAt)

        viewModel.select(MeasurementType.WAIST)
        assertTrue(viewModel.uiState.first { it.type == MeasurementType.WAIST }.entries.isEmpty())
        viewModel.delete(saved.id)
        assertTrue(measurements.entries.value.isEmpty())
    }

    @Test
    fun `history rows are grouped per workout, newest first`() {
        val rows = listOf(
            HistorySetRow(2, at("2026-12-15"), "Bench", Measure.REPS, 8, 60.0),
            HistorySetRow(2, at("2026-12-15"), "Bench", Measure.REPS, 6, 62.5),
            HistorySetRow(1, at("2026-12-08"), "Bench press", Measure.REPS, 10, 55.0),
        )
        val grouped = RoomHistoryRepository.group(rows)
        assertEquals(listOf(2L, 1L), grouped.map { it.sessionId })
        assertEquals(listOf(8, 6), grouped.first().sets.map { it.amount })
        assertEquals("Bench press", grouped.last().exerciseName)
    }
}
