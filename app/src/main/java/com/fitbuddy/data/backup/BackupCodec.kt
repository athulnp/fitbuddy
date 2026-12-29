package com.fitbuddy.data.backup

import com.fitbuddy.domain.model.DayDraft
import com.fitbuddy.domain.model.ExerciseDraft
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.domain.progress.MeasurementRules
import com.fitbuddy.domain.validation.ProfileRules
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Why a file cannot be restored or imported. Each maps to one plain-language message. */
sealed interface FileProblem {
    /** Larger than any real backup; refused before parsing. */
    data object TooLarge : FileProblem

    data object Unreadable : FileProblem

    /** Not JSON, or JSON that is not a FitBuddy file. */
    data object NotFitBuddyFile : FileProblem

    /** A shared workout opened as a backup. */
    data object SharedWorkoutNotBackup : FileProblem

    /** A backup opened as a shared workout. */
    data object BackupNotSharedWorkout : FileProblem

    data class NewerVersion(val version: Int) : FileProblem

    /** Recognisable but structurally broken: missing fields, unknown values. */
    data object Damaged : FileProblem

    /** Well-formed, but its contents do not fit together. */
    data class Inconsistent(val issue: Issue) : FileProblem

    data object NoKnownExercises : FileProblem

    enum class Issue { DUPLICATE_ID, MISSING_REFERENCE, UNKNOWN_EXERCISE, UNKNOWN_EQUIPMENT, INVALID_VALUE }
}

sealed interface Decoded<out T> {
    data class Ok<T>(val value: T) : Decoded<T>
    data class Failed(val problem: FileProblem) : Decoded<Nothing>
}

/** Catalogue ids present in this app version; backups may only reference these. */
data class CatalogIds(val exercises: Set<String>, val equipment: Set<String>)

data class BackupSummary(
    val exportedAt: Long,
    val hasProfile: Boolean,
    val locations: Int,
    val plans: Int,
    val workouts: Int,
    val records: Int,
    val measurements: Int,
)

fun BackupFile.summary() = BackupSummary(
    exportedAt = exportedAt,
    hasProfile = profile != null,
    locations = locations.size,
    plans = plans.size,
    workouts = workouts.size,
    records = personalRecords.size,
    measurements = measurements.size,
)

/** A shared workout ready to save; exercises missing from this app's catalogue are left out. */
data class SharedImport(val workout: SharedWorkout, val unknownExercises: Int) {
    fun toDraft(known: Set<String>) = PlanDraft(
        name = workout.name.trim(),
        splitType = workout.splitType,
        locationId = null,
        days = workout.days.map { day ->
            DayDraft(
                name = day.name.trim(),
                exercises = day.exercises.filter { it.exerciseId in known }.map {
                    ExerciseDraft(it.exerciseId, ExerciseTargets(it.sets, it.repsMin, it.repsMax, null, it.restSeconds, it.measure))
                },
            )
        },
    )
}

/** Parsing, validation and encoding. Pure Kotlin; callers run it off the main thread. */
object BackupCodec {
    const val MAX_BACKUP_BYTES = 50L * 1024 * 1024
    const val MAX_SHARED_BYTES = 512L * 1024

    private val json = Json {
        ignoreUnknownKeys = true // Newer files may add optional fields within a version.
        explicitNulls = false
        encodeDefaults = true
    }
    private val prettyJson = Json(json) { prettyPrint = true }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** Shared workouts are small and may be read by people, so they are indented. */
    fun encode(workout: SharedWorkout): String = prettyJson.encodeToString(SharedWorkout.serializer(), workout)

    fun decodeBackup(text: String, catalog: CatalogIds): Decoded<BackupFile> {
        val element = header(text, BackupFile.FORMAT, BackupFile.CURRENT_VERSION).let {
            if (it is Decoded.Failed) return it
            (it as Decoded.Ok).value
        }
        val file = try {
            json.decodeFromJsonElement(BackupFile.serializer(), element)
        } catch (_: SerializationException) {
            return Decoded.Failed(FileProblem.Damaged)
        } catch (_: IllegalArgumentException) {
            return Decoded.Failed(FileProblem.Damaged)
        }
        val issue = BackupValidator.firstIssue(file, catalog)
        return if (issue == null) Decoded.Ok(file) else Decoded.Failed(FileProblem.Inconsistent(issue))
    }

    fun decodeShared(text: String, knownExercises: Set<String>): Decoded<SharedImport> {
        val element = header(text, SharedWorkout.FORMAT, SharedWorkout.CURRENT_VERSION).let {
            if (it is Decoded.Failed) return it
            (it as Decoded.Ok).value
        }
        val workout = try {
            json.decodeFromJsonElement(SharedWorkout.serializer(), element)
        } catch (_: SerializationException) {
            return Decoded.Failed(FileProblem.Damaged)
        } catch (_: IllegalArgumentException) {
            return Decoded.Failed(FileProblem.Damaged)
        }
        BackupValidator.firstIssue(workout)?.let { return Decoded.Failed(FileProblem.Inconsistent(it)) }
        val all = workout.days.flatMap { it.exercises }
        val unknown = all.count { it.exerciseId !in knownExercises }
        if (all.isNotEmpty() && unknown == all.size) return Decoded.Failed(FileProblem.NoKnownExercises)
        return Decoded.Ok(SharedImport(workout, unknown))
    }

    /** Checks the format marker and version before decoding the whole file. */
    private fun header(text: String, format: String, supportedVersion: Int): Decoded<JsonElement> {
        val element = try {
            json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            return Decoded.Failed(FileProblem.NotFitBuddyFile)
        }
        val obj = element as? JsonObject ?: return Decoded.Failed(FileProblem.NotFitBuddyFile)
        val marker = (obj["format"] as? JsonPrimitive)?.contentOrNull
        if (marker != format) {
            return Decoded.Failed(
                when {
                    format == BackupFile.FORMAT && marker == SharedWorkout.FORMAT -> FileProblem.SharedWorkoutNotBackup
                    format == SharedWorkout.FORMAT && marker == BackupFile.FORMAT -> FileProblem.BackupNotSharedWorkout
                    else -> FileProblem.NotFitBuddyFile
                },
            )
        }
        val version = try {
            obj["formatVersion"]?.jsonPrimitive?.intOrNull
        } catch (_: IllegalArgumentException) {
            null
        }
        return when {
            version == null || version < 1 -> Decoded.Failed(FileProblem.Damaged)
            version > supportedVersion -> Decoded.Failed(FileProblem.NewerVersion(version))
            else -> Decoded.Ok(element)
        }
    }
}

internal object BackupValidator {
    fun firstIssue(file: BackupFile, catalog: CatalogIds, currentYear: Int = java.time.Year.now().value): FileProblem.Issue? {
        val issues = sequence {
            file.profile?.let { yield(profileIssue(it, currentYear)) }

            yield(duplicates(file.locations.map { it.id }))
            file.locations.forEach { location ->
                if (location.name.isBlank()) yield(FileProblem.Issue.INVALID_VALUE)
                if (location.equipmentIds.any { it !in catalog.equipment }) yield(FileProblem.Issue.UNKNOWN_EQUIPMENT)
            }
            val locationIds = file.locations.map { it.id }.toSet()

            yield(duplicates(file.plans.map { it.id }))
            val days = file.plans.flatMap { it.days }
            yield(duplicates(days.map { it.id }))
            file.plans.forEach { plan ->
                if (plan.name.isBlank() || plan.name.length > WorkoutRules.MAX_PLAN_NAME) yield(FileProblem.Issue.INVALID_VALUE)
                if (plan.days.size > WorkoutRules.MAX_DAYS_PER_PLAN) yield(FileProblem.Issue.INVALID_VALUE)
                if (plan.locationId != null && plan.locationId !in locationIds) yield(FileProblem.Issue.MISSING_REFERENCE)
                plan.days.forEach { day ->
                    if (day.name.isBlank() || day.name.length > WorkoutRules.MAX_DAY_NAME) yield(FileProblem.Issue.INVALID_VALUE)
                    if (day.exercises.size > WorkoutRules.MAX_EXERCISES_PER_DAY) yield(FileProblem.Issue.INVALID_VALUE)
                    day.exercises.forEach { exercise ->
                        if (exercise.exerciseId !in catalog.exercises) yield(FileProblem.Issue.UNKNOWN_EXERCISE)
                        val targets = ExerciseTargets(
                            exercise.sets, exercise.repsMin, exercise.repsMax,
                            exercise.targetWeightKg, exercise.restSeconds, exercise.measure,
                        )
                        if (WorkoutRules.validate(targets).isNotEmpty()) yield(FileProblem.Issue.INVALID_VALUE)
                    }
                }
            }
            val dayIds = days.map { it.id }.toSet()

            yield(duplicates(file.schedule.map { it.dayOfWeek.toLong() }))
            file.schedule.forEach { entry ->
                if (entry.dayOfWeek !in 1..7) yield(FileProblem.Issue.INVALID_VALUE)
                if (entry.dayId !in dayIds) yield(FileProblem.Issue.MISSING_REFERENCE)
            }

            yield(duplicates(file.workouts.map { it.id }))
            file.workouts.forEach { workout ->
                if (workout.endedAt < workout.startedAt || workout.pausedMillis < 0) yield(FileProblem.Issue.INVALID_VALUE)
                if (workout.sourceDayId != null && workout.sourceDayId !in dayIds) yield(FileProblem.Issue.MISSING_REFERENCE)
                if (workout.locationId != null && workout.locationId !in locationIds) yield(FileProblem.Issue.MISSING_REFERENCE)
                workout.exercises.forEach { exercise ->
                    if (exercise.exerciseId !in catalog.exercises) yield(FileProblem.Issue.UNKNOWN_EXERCISE)
                    if (exercise.plannedExerciseId != null && exercise.plannedExerciseId !in catalog.exercises) {
                        yield(FileProblem.Issue.UNKNOWN_EXERCISE)
                    }
                    if (exercise.targetSets < 0 || exercise.restSeconds < 0) yield(FileProblem.Issue.INVALID_VALUE)
                    exercise.sets.forEach { set ->
                        if ((set.actualReps ?: 0) < 0 || (set.actualWeightKg ?: 0.0) < 0.0) yield(FileProblem.Issue.INVALID_VALUE)
                    }
                }
            }
            val workoutIds = file.workouts.map { it.id }.toSet()

            file.personalRecords.forEach { record ->
                if (record.workoutId !in workoutIds) yield(FileProblem.Issue.MISSING_REFERENCE)
                if (record.exerciseId !in catalog.exercises) yield(FileProblem.Issue.UNKNOWN_EXERCISE)
                if (record.value < 0.0) yield(FileProblem.Issue.INVALID_VALUE)
            }
            file.measurements.forEach { measurement ->
                if (!MeasurementRules.isValid(measurement.type, measurement.value)) yield(FileProblem.Issue.INVALID_VALUE)
            }
        }
        return issues.firstOrNull { it != null }
    }

    fun firstIssue(workout: SharedWorkout): FileProblem.Issue? {
        if (workout.name.isBlank() || workout.name.length > WorkoutRules.MAX_PLAN_NAME) return FileProblem.Issue.INVALID_VALUE
        if (workout.days.isEmpty() || workout.days.size > WorkoutRules.MAX_DAYS_PER_PLAN) return FileProblem.Issue.INVALID_VALUE
        workout.days.forEach { day ->
            if (day.name.isBlank() || day.name.length > WorkoutRules.MAX_DAY_NAME) return FileProblem.Issue.INVALID_VALUE
            if (day.exercises.size > WorkoutRules.MAX_EXERCISES_PER_DAY) return FileProblem.Issue.INVALID_VALUE
            day.exercises.forEach {
                val targets = ExerciseTargets(it.sets, it.repsMin, it.repsMax, null, it.restSeconds, it.measure)
                if (WorkoutRules.validate(targets).isNotEmpty()) return FileProblem.Issue.INVALID_VALUE
            }
        }
        return null
    }

    private fun duplicates(ids: List<Long>) = if (ids.size != ids.toSet().size) FileProblem.Issue.DUPLICATE_ID else null

    private fun profileIssue(profile: BackupProfile, currentYear: Int): FileProblem.Issue? {
        val asDomain = UserProfile(
            displayName = profile.displayName,
            birthYear = profile.birthYear,
            heightCm = profile.heightCm,
            experience = profile.experience,
            goals = profile.goals.toSet(),
            daysPerWeek = profile.daysPerWeek,
            sessionMinutes = profile.sessionMinutes,
            avoidedMovements = profile.avoidedMovements.toSet(),
            preferredMuscles = profile.preferredMuscles.toSet(),
            limitationsNote = profile.limitationsNote,
            createdAtEpochMillis = profile.createdAt,
            updatedAtEpochMillis = profile.updatedAt,
        )
        return if (ProfileRules.validate(asDomain, currentYear).isEmpty()) null else FileProblem.Issue.INVALID_VALUE
    }
}
