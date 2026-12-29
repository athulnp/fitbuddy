package com.fitbuddy.data.backup

import com.fitbuddy.core.database.ExerciseSeeder
import com.fitbuddy.core.database.FitBuddyDatabase
import com.fitbuddy.domain.repository.WorkoutPlanRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SharedFile(val planName: String, val json: String) {
    /** A readable, filesystem-safe name such as `push-pull-legs-fitbuddy.json`. */
    val fileName: String
        get() {
            val slug = planName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).trim('-')
            return "${slug.ifEmpty { "workout" }}-fitbuddy.json"
        }
}

/** Turns a plan into a shareable file and a received file back into a plan. */
class WorkoutSharing(
    database: FitBuddyDatabase,
    private val exerciseSeeder: ExerciseSeeder,
    private val planRepository: WorkoutPlanRepository,
) {
    private val planDao = database.workoutPlanDao()
    private val backupDao = database.backupDao()

    /** The plan as a shared-workout file, or null when the plan no longer exists. */
    suspend fun export(planId: Long): SharedFile? {
        val plan = planDao.plan(planId) ?: return null
        val names = exerciseNames()
        val days = planDao.daysOf(planId).map { day ->
            SharedDay(
                name = day.name,
                exercises = planDao.exercisesOf(day.id).map {
                    SharedExercise(it.exerciseId, names[it.exerciseId].orEmpty(), it.sets, it.repsMin, it.repsMax, it.restSeconds, it.measure)
                },
            )
        }
        val workout = SharedWorkout(name = plan.name, splitType = plan.splitType, days = days)
        return SharedFile(plan.name, withContext(Dispatchers.Default) { BackupCodec.encode(workout) })
    }

    suspend fun read(text: String): Decoded<SharedImport> {
        val known = knownExercises()
        return withContext(Dispatchers.Default) { BackupCodec.decodeShared(text, known) }
    }

    /** Exercise names by catalogue id, for the import preview. */
    suspend fun exerciseNames(): Map<String, String> {
        exerciseSeeder.ensureSeeded()
        return backupDao.exerciseNames().associate { it.id to it.name }
    }

    /** Saves the shared workout as a new plan and returns its id. */
    suspend fun save(import: SharedImport): Long = planRepository.savePlan(import.toDraft(knownExercises()))

    private suspend fun knownExercises(): Set<String> {
        exerciseSeeder.ensureSeeded()
        return backupDao.exerciseIds().toSet()
    }
}
