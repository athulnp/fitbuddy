package com.fitbuddy.data.repository

import androidx.room.withTransaction
import com.fitbuddy.core.database.ExerciseSeeder
import com.fitbuddy.core.database.FitBuddyDatabase
import com.fitbuddy.core.database.entity.PersonalRecordEntity
import com.fitbuddy.core.database.entity.WorkoutSessionEntity
import com.fitbuddy.core.database.entity.WorkoutSessionExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutSetEntity
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.LastPerformance
import com.fitbuddy.domain.model.SessionExercise
import com.fitbuddy.domain.model.SessionState
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.WorkoutSession
import com.fitbuddy.domain.model.WorkoutSet
import com.fitbuddy.domain.planner.WorkoutRules
import com.fitbuddy.domain.progress.PersonalRecords
import com.fitbuddy.domain.progress.SetPerformance
import com.fitbuddy.domain.repository.WorkoutSessionRepository
import com.fitbuddy.domain.session.SessionAction
import com.fitbuddy.domain.session.SessionStateMachine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn

class RoomWorkoutSessionRepository(
    private val database: FitBuddyDatabase,
    private val exerciseSeeder: ExerciseSeeder,
    private val clock: () -> Long = System::currentTimeMillis,
) : WorkoutSessionRepository {

    private val dao = database.workoutSessionDao()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeActiveSession(): Flow<WorkoutSession?> =
        dao.observeActiveId().distinctUntilChanged().flatMapLatest { id -> if (id == null) flowOf(null) else observeSession(id) }

    override fun observeSession(id: Long): Flow<WorkoutSession?> = combine(
        dao.observeSession(id),
        dao.observeExercises(id),
        dao.observeSets(id),
    ) { session, exercises, sets ->
        session?.let { entity ->
            val setsByExercise = sets.groupBy { it.sessionExerciseId }
            entity.toDomain(exercises.map { it.toDomain(setsByExercise[it.id].orEmpty()) })
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun activeSessionId(): Long? = dao.activeId()

    override suspend fun startFromDay(dayId: Long): Long {
        exerciseSeeder.ensureSeeded()
        return database.withTransaction {
            dao.activeId()?.let { return@withTransaction it }
            val planDao = database.workoutPlanDao()
            val day = checkNotNull(planDao.day(dayId)) { "Day $dayId not found" }
            val plan = checkNotNull(planDao.plan(day.planId)) { "Plan ${day.planId} not found" }
            val sessionId = dao.insertSession(newSession(plan.name, day.name, day.id, plan.locationId))
            planDao.exercisesOf(dayId).forEachIndexed { position, planned ->
                val name = database.exerciseDao().exercise(planned.exerciseId)?.name ?: planned.exerciseId
                val targets = ExerciseTargets(
                    planned.sets, planned.repsMin, planned.repsMax, planned.targetWeightKg, planned.restSeconds, planned.measure,
                )
                insertExercise(sessionId, position, planned.exerciseId, planned.exerciseId, name, targets)
            }
            sessionId
        }
    }

    override suspend fun startEmpty(): Long = database.withTransaction {
        dao.activeId() ?: dao.insertSession(newSession(planName = null, dayName = null, dayId = null, locationId = null))
    }

    override suspend fun addExercise(sessionId: Long, exerciseId: String): Long {
        exerciseSeeder.ensureSeeded()
        return database.withTransaction {
            requireActive(sessionId, SessionAction.EDIT)
            val exercise = checkNotNull(database.exerciseDao().exercise(exerciseId)) { "Exercise $exerciseId not found" }
            insertExercise(
                sessionId, dao.nextPosition(sessionId), plannedId = null, exerciseId, exercise.name,
                WorkoutRules.defaultTargetsFor(exercise.measure),
            )
        }
    }

    override suspend fun completeSet(setId: Long, amount: Int, weightKg: Double?, rpe: Int?) = database.withTransaction {
        val set = checkNotNull(dao.set(setId)) { "Set $setId not found" }
        val exercise = checkNotNull(dao.exercise(set.sessionExerciseId))
        val session = checkNotNull(dao.session(exercise.sessionId))
        val isNew = set.status == SetStatus.PLANNED
        require(SessionStateMachine.allows(session.state, if (isNew) SessionAction.RECORD_SET else SessionAction.EDIT)) {
            "Cannot record a set in a ${session.state} session"
        }
        require(amount in WorkoutRules.amountRange(exercise.measure)) { "Amount $amount out of range" }
        require(weightKg == null || weightKg in WorkoutRules.WEIGHT_KG) { "Weight $weightKg out of range" }
        require(rpe == null || rpe in RPE) { "RPE $rpe out of range" }
        val now = clock()
        dao.updateSet(
            set.copy(
                status = SetStatus.COMPLETED,
                actualReps = amount,
                actualWeightKg = weightKg,
                rpe = rpe,
                completedAt = set.completedAt ?: now,
            ),
        )
        // Rest starts only for a new set while something is left to do; after the last set
        // any rest still running from the previous one is cleared.
        if (isNew) {
            val remaining = dao.plannedSetCount(session.id)
            when {
                remaining == 0 -> dao.updateSession(session.copy(restEndsAt = null, restTotalSeconds = null))
                exercise.restSeconds > 0 ->
                    dao.updateSession(session.copy(restEndsAt = now + exercise.restSeconds * 1_000L, restTotalSeconds = exercise.restSeconds))
            }
        }
    }

    override suspend fun reopenSet(setId: Long) = database.withTransaction {
        val set = checkNotNull(dao.set(setId))
        requireActive(checkNotNull(dao.exercise(set.sessionExerciseId)).sessionId, SessionAction.EDIT)
        dao.updateSet(set.copy(status = SetStatus.PLANNED, actualReps = null, actualWeightKg = null, rpe = null, completedAt = null))
    }

    override suspend fun addSet(sessionExerciseId: Long): Long = database.withTransaction {
        val exercise = checkNotNull(dao.exercise(sessionExerciseId))
        requireActive(exercise.sessionId, SessionAction.EDIT)
        val next = (dao.setsOf(sessionExerciseId).maxOfOrNull { it.setNumber } ?: 0) + 1
        if (exercise.skipped) dao.updateExercise(exercise.copy(skipped = false))
        dao.insertSets(listOf(plannedSet(sessionExerciseId, next))).single()
    }

    override suspend fun removeSet(setId: Long) = database.withTransaction {
        val set = checkNotNull(dao.set(setId))
        require(set.status == SetStatus.PLANNED) { "Completed sets cannot be removed" }
        requireActive(checkNotNull(dao.exercise(set.sessionExerciseId)).sessionId, SessionAction.EDIT)
        dao.deleteSet(setId)
        renumber(set.sessionExerciseId)
    }

    override suspend fun replaceExercise(sessionExerciseId: Long, newExerciseId: String) {
        exerciseSeeder.ensureSeeded()
        database.withTransaction {
            val current = checkNotNull(dao.exercise(sessionExerciseId))
            requireActive(current.sessionId, SessionAction.EDIT)
            val replacement = checkNotNull(database.exerciseDao().exercise(newExerciseId)) { "Exercise $newExerciseId not found" }
            // Switching between reps and seconds needs fresh amounts; sets and rest carry over.
            val targets = current.targets().let { old ->
                if (old.measure == replacement.measure) old
                else WorkoutRules.defaultTargetsFor(replacement.measure).copy(sets = old.sets, restSeconds = old.restSeconds)
            }
            val sets = dao.setsOf(sessionExerciseId)
            val planned = sets.filter { it.status == SetStatus.PLANNED }
            if (sets.none { it.status == SetStatus.COMPLETED }) {
                dao.updateExercise(current.withExercise(newExerciseId, replacement.name, targets).copy(skipped = false))
            } else {
                // Completed sets stay recorded against what was actually done.
                dao.shiftPositionsAfter(current.sessionId, current.position)
                val newId = dao.insertExercise(
                    current.withExercise(newExerciseId, replacement.name, targets).copy(id = 0, position = current.position + 1, skipped = false),
                )
                if (planned.isEmpty()) {
                    dao.insertSets(listOf(plannedSet(newId, 1)))
                } else {
                    dao.updateSets(planned.mapIndexed { index, set -> set.copy(sessionExerciseId = newId, setNumber = index + 1) })
                }
            }
        }
    }

    override suspend fun setSkipped(sessionExerciseId: Long, skipped: Boolean) = database.withTransaction {
        val exercise = checkNotNull(dao.exercise(sessionExerciseId))
        requireActive(exercise.sessionId, SessionAction.EDIT)
        dao.updateExercise(exercise.copy(skipped = skipped))
    }

    override suspend fun pause(sessionId: Long) = transition(sessionId) { SessionStateMachine.pause(it, clock()) }

    override suspend fun resume(sessionId: Long) = transition(sessionId) { SessionStateMachine.resume(it, clock()) }

    /** Finishing also records any personal bests beaten, in the same transaction. */
    override suspend fun finish(sessionId: Long) = database.withTransaction {
        transition(sessionId) { SessionStateMachine.finish(it, clock()) }
        recordPersonalBests(sessionId)
    }

    override suspend fun cancel(sessionId: Long) = transition(sessionId) { SessionStateMachine.cancel(it, clock()) }

    override suspend fun skipRest(sessionId: Long) = database.withTransaction {
        val session = requireActive(sessionId, SessionAction.EDIT)
        dao.updateSession(session.copy(restEndsAt = null, restTotalSeconds = null))
    }

    override suspend fun extendRest(sessionId: Long, seconds: Int) = database.withTransaction {
        val session = requireActive(sessionId, SessionAction.EDIT)
        val now = clock()
        val reference = session.pausedAt ?: now
        val currentEnd = session.restEndsAt?.takeIf { it > reference } ?: reference
        dao.updateSession(
            session.copy(
                restEndsAt = currentEnd + seconds * 1_000L,
                restTotalSeconds = ((currentEnd - reference) / 1_000L).toInt() + seconds,
            ),
        )
    }

    override suspend fun setNotes(sessionId: Long, notes: String) = database.withTransaction {
        val session = checkNotNull(dao.session(sessionId))
        require(session.state != SessionState.CANCELLED) { "Session was cancelled" }
        dao.updateSession(session.copy(notes = notes.take(MAX_NOTES)))
    }

    override suspend fun lastPerformance(exerciseId: String, excludingSessionId: Long): LastPerformance? {
        val entry = dao.lastPerformed(exerciseId, excludingSessionId) ?: return null
        val session = dao.session(entry.sessionId) ?: return null
        val sets = dao.setsOf(entry.id).filter { it.status == SetStatus.COMPLETED }.map { it.toDomain() }
        return LastPerformance(session.startedAt, entry.measure, sets)
    }

    private suspend fun transition(sessionId: Long, change: (WorkoutSession) -> WorkoutSession) = database.withTransaction {
        val entity = checkNotNull(dao.session(sessionId)) { "Session $sessionId not found" }
        val updated = change(entity.toDomain(emptyList()))
        dao.updateSession(
            entity.copy(
                state = updated.state,
                endedAt = updated.endedAt,
                pausedAt = updated.pausedAt,
                pausedMillis = updated.pausedMillis,
                restEndsAt = updated.restEndsAt,
                restTotalSeconds = updated.restTotalSeconds,
            ),
        )
    }

    private suspend fun recordPersonalBests(sessionId: Long) {
        val session = checkNotNull(dao.session(sessionId))
        val progress = database.progressDao()
        val records = dao.exercisesOf(sessionId).groupBy { it.exerciseId }.flatMap { (exerciseId, entries) ->
            val current = entries.flatMap { entry ->
                dao.setsOf(entry.id).filter { it.status == SetStatus.COMPLETED }
                    .map { SetPerformance(it.actualReps ?: 0, it.actualWeightKg, entry.measure) }
            }
            if (current.isEmpty()) return@flatMap emptyList()
            val previous = progress.setsBefore(exerciseId, sessionId, session.startedAt).map { it.toPerformance() }
            PersonalRecords.newRecords(previous, current).map { (type, value) ->
                PersonalRecordEntity(
                    exerciseId = exerciseId,
                    exerciseName = entries.first().exerciseName,
                    type = type,
                    value = value,
                    sessionId = sessionId,
                    achievedAt = session.endedAt ?: clock(),
                )
            }
        }
        if (records.isNotEmpty()) progress.insertRecords(records)
    }

    private suspend fun requireActive(sessionId: Long, action: SessionAction): WorkoutSessionEntity {
        val session = checkNotNull(dao.session(sessionId)) { "Session $sessionId not found" }
        require(SessionStateMachine.allows(session.state, action)) { "$action not allowed in a ${session.state} session" }
        return session
    }

    private suspend fun renumber(sessionExerciseId: Long) {
        dao.updateSets(dao.setsOf(sessionExerciseId).mapIndexed { index, set -> set.copy(setNumber = index + 1) })
    }

    private fun newSession(planName: String?, dayName: String?, dayId: Long?, locationId: Long?) = WorkoutSessionEntity(
        state = SessionState.IN_PROGRESS,
        planName = planName,
        dayName = dayName,
        sourceDayId = dayId,
        locationId = locationId,
        startedAt = clock(),
        endedAt = null,
        pausedAt = null,
        pausedMillis = 0,
        restEndsAt = null,
        restTotalSeconds = null,
        notes = "",
    )

    private suspend fun insertExercise(
        sessionId: Long,
        position: Int,
        plannedId: String?,
        exerciseId: String,
        name: String,
        targets: ExerciseTargets,
    ): Long {
        val id = dao.insertExercise(
            WorkoutSessionExerciseEntity(
                sessionId = sessionId,
                position = position,
                plannedExerciseId = plannedId,
                exerciseId = exerciseId,
                exerciseName = name,
                measure = targets.measure,
                targetSets = targets.sets,
                repsMin = targets.repsMin,
                repsMax = targets.repsMax,
                targetWeightKg = targets.targetWeightKg,
                restSeconds = targets.restSeconds,
                skipped = false,
            ),
        )
        dao.insertSets((1..targets.sets).map { plannedSet(id, it) })
        return id
    }

    private fun plannedSet(sessionExerciseId: Long, number: Int) = WorkoutSetEntity(
        sessionExerciseId = sessionExerciseId,
        setNumber = number,
        status = SetStatus.PLANNED,
        actualReps = null,
        actualWeightKg = null,
        rpe = null,
        completedAt = null,
    )

    private fun WorkoutSessionExerciseEntity.targets() =
        ExerciseTargets(targetSets, repsMin, repsMax, targetWeightKg, restSeconds, measure)

    private fun WorkoutSessionExerciseEntity.withExercise(id: String, name: String, targets: ExerciseTargets) = copy(
        exerciseId = id,
        exerciseName = name,
        measure = targets.measure,
        targetSets = targets.sets,
        repsMin = targets.repsMin,
        repsMax = targets.repsMax,
        targetWeightKg = targets.targetWeightKg,
        restSeconds = targets.restSeconds,
    )

    private fun WorkoutSessionEntity.toDomain(exercises: List<SessionExercise>) = WorkoutSession(
        id = id,
        state = state,
        planName = planName,
        dayName = dayName,
        sourceDayId = sourceDayId,
        locationId = locationId,
        startedAt = startedAt,
        endedAt = endedAt,
        pausedAt = pausedAt,
        pausedMillis = pausedMillis,
        restEndsAt = restEndsAt,
        restTotalSeconds = restTotalSeconds,
        notes = notes,
        exercises = exercises,
    )

    private fun WorkoutSessionExerciseEntity.toDomain(sets: List<WorkoutSetEntity>) = SessionExercise(
        id = id,
        position = position,
        plannedExerciseId = plannedExerciseId,
        exerciseId = exerciseId,
        exerciseName = exerciseName,
        targets = targets(),
        skipped = skipped,
        sets = sets.map { it.toDomain() },
    )

    private fun WorkoutSetEntity.toDomain() = WorkoutSet(id, setNumber, status, actualReps, actualWeightKg, rpe, completedAt)

    companion object {
        val RPE = 1..10
        const val MAX_NOTES = 1_000
    }
}
