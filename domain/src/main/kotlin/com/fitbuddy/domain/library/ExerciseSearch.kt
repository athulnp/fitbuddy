package com.fitbuddy.domain.library

import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.WorkoutLocation

/** Empty sets and a null location mean "no restriction". */
data class ExerciseFilter(
    val query: String = "",
    val muscles: Set<MuscleGroup> = emptySet(),
    val equipmentIds: Set<String> = emptySet(),
    val difficulties: Set<Difficulty> = emptySet(),
    val location: WorkoutLocation? = null,
)

/**
 * In-memory search. The catalogue is a few hundred rows, so filtering a list
 * takes well under a millisecond and needs no SQL per filter combination.
 */
object ExerciseSearch {

    /** Keeps the given order, except that with a query the closest names come first: the same, then starting with it. */
    fun filter(exercises: List<Exercise>, filter: ExerciseFilter): List<Exercise> {
        val query = normalize(filter.query)
        val tokens = query.split(' ').filter { it.isNotEmpty() }
        val matching = exercises.filter { exercise ->
            (tokens.isEmpty() || normalize(exercise.name).let { name -> tokens.all { it in name } }) &&
                (filter.muscles.isEmpty() || exercise.primaryMuscles.any { it in filter.muscles }) &&
                (filter.equipmentIds.isEmpty() || exercise.equipmentOrBodyweight.any { it in filter.equipmentIds }) &&
                (filter.difficulties.isEmpty() || exercise.difficulty in filter.difficulties) &&
                (filter.location == null || exercise.canBeDoneAt(filter.location))
        }
        if (tokens.isEmpty()) return matching
        return matching.sortedBy { exercise ->
            val name = normalize(exercise.name)
            when {
                name == query -> 0
                name.startsWith(query) -> 1
                else -> 2
            }
        }
    }

    /** Lower case with punctuation as spaces, so "pull up" matches "Pull-up". */
    private fun normalize(text: String): String = text.lowercase().replace(NON_ALPHANUMERIC, " ").trim()

    private val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")
}
