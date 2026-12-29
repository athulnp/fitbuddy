package com.fitbuddy.data.backup

import androidx.room.withTransaction
import com.fitbuddy.core.database.CatalogSeeder
import com.fitbuddy.core.database.ExerciseSeeder
import com.fitbuddy.core.database.FitBuddyDatabase
import com.fitbuddy.core.database.entity.MeasurementEntity
import com.fitbuddy.core.database.entity.PersonalRecordEntity
import com.fitbuddy.core.database.entity.UserEquipmentEntity
import com.fitbuddy.core.database.entity.UserFitnessGoalEntity
import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.core.database.entity.WorkoutDayEntity
import com.fitbuddy.core.database.entity.WorkoutExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutLocationEntity
import com.fitbuddy.core.database.entity.WorkoutPlanEntity
import com.fitbuddy.core.database.entity.WorkoutScheduleEntity
import com.fitbuddy.core.database.entity.WorkoutSessionEntity
import com.fitbuddy.core.database.entity.WorkoutSessionExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutSetEntity
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SessionState
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Merge adds what is missing and keeps everything already on the phone; Replace makes the
 * app match the backup exactly.
 */
enum class RestoreMode { MERGE, REPLACE }

data class RestoreResult(
    val profileRestored: Boolean,
    val locationsAdded: Int,
    val plansAdded: Int,
    val plansSkipped: Int,
    val workoutsAdded: Int,
    val workoutsSkipped: Int,
    val measurementsAdded: Int,
    val measurementsSkipped: Int,
)

sealed interface RestoreOutcome {
    data class Done(val result: RestoreResult) : RestoreOutcome

    /** Replace would delete the workout in progress, so it waits until that is finished. */
    data object WorkoutInProgress : RestoreOutcome
}

/** Full backup and restore of the user's data, each in one database transaction. */
class BackupManager(
    private val database: FitBuddyDatabase,
    private val catalogSeeder: CatalogSeeder,
    private val exerciseSeeder: ExerciseSeeder,
    private val preferences: UserPreferencesRepository,
    private val appVersion: String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.backupDao()

    suspend fun createBackup(): String {
        val weightUnit = preferences.preferences.first().weightUnit
        // One read transaction gives a consistent snapshot even if a set is saved meanwhile.
        val file = database.withTransaction { snapshot() }
            .copy(weightUnit = weightUnit, exportedAt = clock(), appVersion = appVersion)
        return withContext(Dispatchers.Default) { BackupCodec.encode(file) }
    }

    suspend fun readBackup(text: String): Decoded<BackupFile> {
        val catalog = catalogIds()
        return withContext(Dispatchers.Default) { BackupCodec.decodeBackup(text, catalog) }
    }

    suspend fun restore(file: BackupFile, mode: RestoreMode): RestoreOutcome {
        catalogIds() // Restored rows reference the catalogues, so they must be seeded first.
        val result = database.withTransaction {
            if (mode == RestoreMode.REPLACE) {
                if (dao.activeSessionCount() > 0) return@withTransaction null
                dao.deleteSessions()
                dao.deletePlans()
                dao.deleteLocations()
                dao.deleteMeasurements()
                dao.deleteProfile()
            }
            insertAll(file)
        } ?: return RestoreOutcome.WorkoutInProgress
        // Preferences live outside the database, so they are written once the transaction commits.
        if (mode == RestoreMode.REPLACE) preferences.setWeightUnit(file.weightUnit)
        return RestoreOutcome.Done(result)
    }

    private suspend fun catalogIds(): CatalogIds {
        catalogSeeder.ensureSeeded()
        exerciseSeeder.ensureSeeded()
        return CatalogIds(dao.exerciseIds().toSet(), dao.equipmentIds().toSet())
    }

    private suspend fun snapshot(): BackupFile {
        val equipmentByLocation = dao.userEquipment().groupBy({ it.locationId }, { it.equipmentId })
        val exercisesByDay = dao.plannedExercises().groupBy { it.dayId }
        val daysByPlan = dao.days().groupBy { it.planId }
        val dayIds = daysByPlan.values.flatten().map { it.id }.toSet()
        val setsByExercise = dao.completedSets().groupBy { it.sessionExerciseId }
        val exercisesBySession = dao.completedSessionExercises().groupBy { it.sessionId }
        val workouts = dao.completedSessions()
        val workoutIds = workouts.map { it.id }.toSet()
        val goals = dao.goalIds().mapNotNull { id -> FitnessGoal.entries.firstOrNull { it.name == id } }

        return BackupFile(
            profile = dao.profile()?.let {
                BackupProfile(
                    displayName = it.displayName,
                    birthYear = it.birthYear,
                    heightCm = it.heightCm,
                    experience = it.experience,
                    goals = goals,
                    daysPerWeek = it.daysPerWeek,
                    sessionMinutes = it.sessionMinutes,
                    avoidedMovements = it.avoidedMovements.toList(),
                    preferredMuscles = it.preferredMuscles.toList(),
                    limitationsNote = it.limitationsNote,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                )
            },
            locations = dao.locations().map {
                BackupLocation(it.id, it.type, it.name, it.createdAt, equipmentByLocation[it.id].orEmpty())
            },
            plans = dao.plans().map { plan ->
                BackupPlan(
                    id = plan.id,
                    name = plan.name,
                    splitType = plan.splitType,
                    locationId = plan.locationId,
                    createdAt = plan.createdAt,
                    updatedAt = plan.updatedAt,
                    days = daysByPlan[plan.id].orEmpty().map { day ->
                        BackupDay(
                            id = day.id,
                            name = day.name,
                            exercises = exercisesByDay[day.id].orEmpty().map {
                                BackupPlannedExercise(it.exerciseId, it.sets, it.repsMin, it.repsMax, it.targetWeightKg, it.restSeconds, it.measure)
                            },
                        )
                    },
                )
            },
            schedule = dao.schedule().map { BackupScheduleEntry(it.dayOfWeek, it.workoutDayId) },
            workouts = workouts.map { session ->
                BackupWorkout(
                    id = session.id,
                    planName = session.planName,
                    dayName = session.dayName,
                    sourceDayId = session.sourceDayId?.takeIf { it in dayIds },
                    locationId = session.locationId,
                    startedAt = session.startedAt,
                    endedAt = session.endedAt ?: session.startedAt,
                    pausedMillis = session.pausedMillis,
                    notes = session.notes,
                    exercises = exercisesBySession[session.id].orEmpty().map { exercise ->
                        BackupWorkoutExercise(
                            plannedExerciseId = exercise.plannedExerciseId,
                            exerciseId = exercise.exerciseId,
                            exerciseName = exercise.exerciseName,
                            measure = exercise.measure,
                            targetSets = exercise.targetSets,
                            repsMin = exercise.repsMin,
                            repsMax = exercise.repsMax,
                            targetWeightKg = exercise.targetWeightKg,
                            restSeconds = exercise.restSeconds,
                            skipped = exercise.skipped,
                            sets = setsByExercise[exercise.id].orEmpty().map {
                                BackupSet(it.setNumber, it.status, it.actualReps, it.actualWeightKg, it.rpe, it.completedAt)
                            },
                        )
                    },
                )
            },
            personalRecords = dao.records().filter { it.sessionId in workoutIds }.map {
                BackupRecord(it.exerciseId, it.exerciseName, it.type, it.value, it.sessionId, it.achievedAt)
            },
            measurements = dao.measurements().map { BackupMeasurement(it.type, it.value, it.measuredAt) },
        )
    }

    /** Inserts the backup, skipping what is already present. After a Replace nothing is. */
    private suspend fun insertAll(file: BackupFile): RestoreResult {
        val profileRestored = file.profile != null && dao.profile() == null
        if (profileRestored) insertProfile(file.profile!!)

        // Locations match by type and name, so "Home" is not added twice.
        val existingLocations = dao.locations()
        val locationIds = mutableMapOf<Long, Long>()
        var locationsAdded = 0
        file.locations.forEach { location ->
            val match = existingLocations.firstOrNull {
                it.type == location.type && it.name.trim().equals(location.name.trim(), ignoreCase = true)
            }
            locationIds[location.id] = match?.id ?: run {
                val id = dao.insertLocation(WorkoutLocationEntity(type = location.type, name = location.name.trim(), createdAt = location.createdAt))
                dao.insertUserEquipment(location.equipmentIds.distinct().map { UserEquipmentEntity(id, it) })
                locationsAdded++
                id
            }
        }

        // A plan is already present when one with the same name, split, days and targets exists.
        val existingPlans = existingPlanDays()
        val dayIds = mutableMapOf<Long, Long>()
        var plansAdded = 0
        var plansSkipped = 0
        file.plans.forEach { plan ->
            val existingDays = existingPlans[plan.signature()]
            if (existingDays != null) {
                plan.days.zip(existingDays).forEach { (day, id) -> dayIds[day.id] = id }
                plansSkipped++
            } else {
                insertPlan(plan, locationIds, dayIds)
                plansAdded++
            }
        }

        // Weekdays that already have a workout keep it.
        val takenWeekdays = dao.schedule().map { it.dayOfWeek }.toSet()
        dao.insertSchedule(
            file.schedule.filter { it.dayOfWeek !in takenWeekdays }.map { WorkoutScheduleEntity(it.dayOfWeek, dayIds.getValue(it.dayId)) },
        )

        // A workout is already present when a finished one started at the same moment.
        val existingStarts = dao.completedSessions().map { it.startedAt }.toSet()
        val workoutIds = mutableMapOf<Long, Long>()
        file.workouts.filter { it.startedAt !in existingStarts }.forEach { workout ->
            workoutIds[workout.id] = insertWorkout(workout, locationIds, dayIds)
        }
        dao.insertRecords(
            file.personalRecords.mapNotNull { record ->
                val sessionId = workoutIds[record.workoutId] ?: return@mapNotNull null
                PersonalRecordEntity(0, record.exerciseId, record.exerciseName, record.type, record.value, sessionId, record.achievedAt)
            },
        )

        val existingMeasurements = dao.measurements().map { it.type to it.measuredAt }.toSet()
        val newMeasurements = file.measurements
            .filter { (it.type to it.measuredAt) !in existingMeasurements }
            .distinctBy { it.type to it.measuredAt }
        dao.insertMeasurements(newMeasurements.map { MeasurementEntity(0, it.type, it.value, it.measuredAt) })

        return RestoreResult(
            profileRestored = profileRestored,
            locationsAdded = locationsAdded,
            plansAdded = plansAdded,
            plansSkipped = plansSkipped,
            workoutsAdded = workoutIds.size,
            workoutsSkipped = file.workouts.size - workoutIds.size,
            measurementsAdded = newMeasurements.size,
            measurementsSkipped = file.measurements.size - newMeasurements.size,
        )
    }

    private suspend fun insertProfile(p: BackupProfile) {
        dao.insertProfile(
            UserProfileEntity(
                displayName = p.displayName,
                birthYear = p.birthYear,
                heightCm = p.heightCm,
                experience = p.experience,
                daysPerWeek = p.daysPerWeek,
                sessionMinutes = p.sessionMinutes,
                avoidedMovements = p.avoidedMovements.toSet(),
                preferredMuscles = p.preferredMuscles.toSet(),
                limitationsNote = p.limitationsNote,
                createdAt = p.createdAt,
                updatedAt = p.updatedAt,
            ),
        )
        dao.insertGoals(p.goals.distinct().map { UserFitnessGoalEntity(UserProfileEntity.SINGLE_PROFILE_ID, it.name) })
    }

    private suspend fun insertPlan(plan: BackupPlan, locationIds: Map<Long, Long>, dayIds: MutableMap<Long, Long>) {
        val planId = dao.insertPlan(
            WorkoutPlanEntity(
                name = plan.name.trim(),
                splitType = plan.splitType,
                locationId = plan.locationId?.let(locationIds::get),
                createdAt = plan.createdAt,
                updatedAt = plan.updatedAt,
            ),
        )
        plan.days.forEachIndexed { position, day ->
            val dayId = dao.insertDay(WorkoutDayEntity(planId = planId, name = day.name.trim(), position = position))
            dayIds[day.id] = dayId
            dao.insertPlannedExercises(
                day.exercises.mapIndexed { index, e ->
                    WorkoutExerciseEntity(
                        dayId = dayId,
                        exerciseId = e.exerciseId,
                        position = index,
                        sets = e.sets,
                        repsMin = e.repsMin,
                        repsMax = e.repsMax,
                        targetWeightKg = e.targetWeightKg,
                        restSeconds = e.restSeconds,
                        measure = e.measure,
                    )
                },
            )
        }
    }

    private suspend fun insertWorkout(workout: BackupWorkout, locationIds: Map<Long, Long>, dayIds: Map<Long, Long>): Long {
        val sessionId = dao.insertSession(
            WorkoutSessionEntity(
                state = SessionState.COMPLETED,
                planName = workout.planName,
                dayName = workout.dayName,
                sourceDayId = workout.sourceDayId?.let(dayIds::get),
                locationId = workout.locationId?.let(locationIds::get),
                startedAt = workout.startedAt,
                endedAt = workout.endedAt,
                pausedAt = null,
                pausedMillis = workout.pausedMillis,
                restEndsAt = null,
                restTotalSeconds = null,
                notes = workout.notes,
            ),
        )
        workout.exercises.forEachIndexed { position, e ->
            val exerciseRowId = dao.insertSessionExercise(
                WorkoutSessionExerciseEntity(
                    sessionId = sessionId,
                    position = position,
                    plannedExerciseId = e.plannedExerciseId,
                    exerciseId = e.exerciseId,
                    exerciseName = e.exerciseName,
                    measure = e.measure,
                    targetSets = e.targetSets,
                    repsMin = e.repsMin,
                    repsMax = e.repsMax,
                    targetWeightKg = e.targetWeightKg,
                    restSeconds = e.restSeconds,
                    skipped = e.skipped,
                ),
            )
            dao.insertSets(
                e.sets.map { WorkoutSetEntity(0, exerciseRowId, it.setNumber, it.status, it.actualReps, it.actualWeightKg, it.rpe, it.completedAt) },
            )
        }
        return sessionId
    }

    private data class PlanSignature(val name: String, val split: SplitType, val days: List<Pair<String, List<TargetsSignature>>>)

    private data class TargetsSignature(
        val exerciseId: String,
        val sets: Int,
        val repsMin: Int,
        val repsMax: Int,
        val weightKg: Double?,
        val restSeconds: Int,
        val measure: Measure,
    )

    private fun BackupPlan.signature() = PlanSignature(
        name.trim().lowercase(),
        splitType,
        days.map { day ->
            day.name.trim().lowercase() to day.exercises.map {
                TargetsSignature(it.exerciseId, it.sets, it.repsMin, it.repsMax, it.targetWeightKg, it.restSeconds, it.measure)
            }
        },
    )

    /** Signature of each plan on the phone, mapped to its day ids in order. */
    private suspend fun existingPlanDays(): Map<PlanSignature, List<Long>> {
        val exercisesByDay = dao.plannedExercises().groupBy { it.dayId }
        val daysByPlan = dao.days().groupBy { it.planId }
        return dao.plans().associate { plan ->
            val days = daysByPlan[plan.id].orEmpty()
            val signature = PlanSignature(
                plan.name.trim().lowercase(),
                plan.splitType,
                days.map { day ->
                    day.name.trim().lowercase() to exercisesByDay[day.id].orEmpty().map {
                        TargetsSignature(it.exerciseId, it.sets, it.repsMin, it.repsMax, it.targetWeightKg, it.restSeconds, it.measure)
                    }
                },
            )
            signature to days.map { it.id }
        }
    }
}
