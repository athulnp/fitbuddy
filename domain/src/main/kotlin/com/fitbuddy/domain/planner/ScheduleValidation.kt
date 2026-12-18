package com.fitbuddy.domain.planner

import com.fitbuddy.domain.model.MuscleGroup
import java.time.DayOfWeek

sealed interface ScheduleWarning {
    /** More training days than the user said they have in their profile. */
    data class MoreDaysThanAvailable(val scheduled: Int, val available: Int) : ScheduleWarning

    /** Two consecutive days (Sunday wraps to Monday) work the same large muscles. */
    data class SameMusclesBackToBack(
        val first: DayOfWeek,
        val second: DayOfWeek,
        val muscles: Set<MuscleGroup>,
    ) : ScheduleWarning

    data object NoRestDay : ScheduleWarning
}

/**
 * Advice only: the user can keep any schedule. Small muscles that recover quickly
 * (abs, core, forearms, calves) are ignored for back-to-back checks.
 */
object ScheduleValidation {

    internal val largeMuscles = setOf(
        MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS,
        MuscleGroup.QUADRICEPS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES,
    )

    /** [musclesByDay] holds the main muscles of the workout scheduled on each day; absent days are rest. */
    fun validate(musclesByDay: Map<DayOfWeek, Set<MuscleGroup>>, availableDays: Int?): List<ScheduleWarning> = buildList {
        if (availableDays != null && musclesByDay.size > availableDays) {
            add(ScheduleWarning.MoreDaysThanAvailable(musclesByDay.size, availableDays))
        }
        if (musclesByDay.size == DayOfWeek.entries.size) add(ScheduleWarning.NoRestDay)
        DayOfWeek.entries.forEach { day ->
            val next = day.plus(1)
            val today = musclesByDay[day]?.large() ?: return@forEach
            val tomorrow = musclesByDay[next]?.large() ?: return@forEach
            val shared = today intersect tomorrow
            if (shared.isNotEmpty()) add(ScheduleWarning.SameMusclesBackToBack(day, next, shared))
        }
    }

    private fun Set<MuscleGroup>.large(): Set<MuscleGroup> =
        if (MuscleGroup.FULL_BODY in this) largeMuscles else this intersect largeMuscles
}
