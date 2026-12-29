package com.fitbuddy.data.backup

import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.RecordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val catalog = CatalogIds(exercises = setOf("EX001", "EX004"), equipment = setOf("barbell", "bench"))

    private val valid = BackupFile(
        appVersion = "1.0.0",
        exportedAt = 1_700_000_000_000,
        weightUnit = WeightUnit.LB,
        profile = BackupProfile(displayName = "Sam", heightCm = 180, createdAt = 1, updatedAt = 2),
        locations = listOf(BackupLocation(id = 7, type = LocationType.GYM, name = "Gym", equipmentIds = listOf("barbell", "bench"))),
        plans = listOf(
            BackupPlan(
                id = 3,
                name = "Strength",
                splitType = SplitType.FULL_BODY,
                locationId = 7,
                days = listOf(BackupDay(id = 30, name = "Day A", exercises = listOf(BackupPlannedExercise("EX004", 3, 6, 8, 60.0, 120)))),
            ),
        ),
        schedule = listOf(BackupScheduleEntry(dayOfWeek = 1, dayId = 30)),
        workouts = listOf(
            BackupWorkout(
                id = 11,
                planName = "Strength",
                dayName = "Day A",
                sourceDayId = 30,
                locationId = 7,
                startedAt = 1_000,
                endedAt = 601_000,
                exercises = listOf(
                    BackupWorkoutExercise(
                        exerciseId = "EX004", exerciseName = "Bench press", targetSets = 1, repsMin = 6, repsMax = 8, restSeconds = 120,
                        sets = listOf(BackupSet(1, SetStatus.COMPLETED, actualReps = 8, actualWeightKg = 60.0, completedAt = 2_000)),
                    ),
                ),
            ),
        ),
        personalRecords = listOf(BackupRecord("EX004", "Bench press", RecordType.HEAVIEST_WEIGHT, 60.0, workoutId = 11, achievedAt = 601_000)),
        measurements = listOf(BackupMeasurement(MeasurementType.BODY_WEIGHT, 80.5, 3_000)),
    )

    private fun decode(text: String) = BackupCodec.decodeBackup(text, catalog)

    private fun problemOf(text: String) = (decode(text) as Decoded.Failed).problem

    private fun problemOf(file: BackupFile) = problemOf(BackupCodec.encode(file))

    @Test
    fun aBackupSurvivesEncodingAndDecodingUnchanged() {
        val decoded = decode(BackupCodec.encode(valid))
        assertEquals(Decoded.Ok(valid), decoded)
        assertEquals(BackupSummary(1_700_000_000_000, true, 1, 1, 1, 1, 1), valid.summary())
    }

    @Test
    fun filesThatAreNotFitBuddyBackupsAreRejectedWithTheReason() {
        assertEquals(FileProblem.NotFitBuddyFile, problemOf("not json at all"))
        assertEquals(FileProblem.NotFitBuddyFile, problemOf("[1, 2, 3]"))
        assertEquals(FileProblem.NotFitBuddyFile, problemOf("""{"format":"something-else","formatVersion":1}"""))
        assertEquals(FileProblem.SharedWorkoutNotBackup, problemOf(BackupCodec.encode(SharedWorkout(name = "A", splitType = SplitType.CUSTOM, days = emptyList()))))
    }

    @Test
    fun versionsAreCheckedBeforeTheContents() {
        assertEquals(FileProblem.NewerVersion(2), problemOf("""{"format":"fitbuddy-backup","formatVersion":2,"plans":"anything"}"""))
        assertEquals(FileProblem.Damaged, problemOf("""{"format":"fitbuddy-backup"}"""))
        assertEquals(FileProblem.Damaged, problemOf("""{"format":"fitbuddy-backup","formatVersion":0}"""))
    }

    @Test
    fun structurallyBrokenFilesAreDamaged() {
        // A required field missing, and an unknown enum value.
        assertEquals(FileProblem.Damaged, problemOf("""{"format":"fitbuddy-backup","formatVersion":1,"plans":[{"id":1}]}"""))
        val unknownSplit = BackupCodec.encode(valid).replace("\"FULL_BODY\"", "\"TEN_DAY_SPLIT\"")
        assertEquals(FileProblem.Damaged, problemOf(unknownSplit))
    }

    @Test
    fun unknownFieldsFromALaterAppVersionAreIgnored() {
        val withExtra = BackupCodec.encode(valid).replaceFirst("{", """{"futureField":{"a":1},""")
        assertEquals(Decoded.Ok(valid), decode(withExtra))
    }

    @Test
    fun brokenReferencesAndDuplicatesAreInconsistent() {
        fun issue(file: BackupFile) = (problemOf(file) as FileProblem.Inconsistent).issue

        assertEquals(FileProblem.Issue.MISSING_REFERENCE, issue(valid.copy(schedule = listOf(BackupScheduleEntry(1, dayId = 999)))))
        assertEquals(FileProblem.Issue.MISSING_REFERENCE, issue(valid.copy(personalRecords = valid.personalRecords.map { it.copy(workoutId = 999) })))
        assertEquals(FileProblem.Issue.MISSING_REFERENCE, issue(valid.copy(plans = valid.plans.map { it.copy(locationId = 999) })))
        assertEquals(FileProblem.Issue.DUPLICATE_ID, issue(valid.copy(workouts = valid.workouts + valid.workouts)))
        assertEquals(FileProblem.Issue.DUPLICATE_ID, issue(valid.copy(schedule = valid.schedule + valid.schedule)))
        assertEquals(FileProblem.Issue.UNKNOWN_EXERCISE, issue(valid.copy(personalRecords = valid.personalRecords.map { it.copy(exerciseId = "EX999") })))
        assertEquals(
            FileProblem.Issue.UNKNOWN_EQUIPMENT,
            issue(valid.copy(locations = valid.locations.map { it.copy(equipmentIds = listOf("hoverboard")) })),
        )
    }

    @Test
    fun valuesOutsideTheAppsRulesAreRejected() {
        fun issue(file: BackupFile) = (problemOf(file) as FileProblem.Inconsistent).issue

        assertEquals(FileProblem.Issue.INVALID_VALUE, issue(valid.copy(measurements = listOf(BackupMeasurement(MeasurementType.BODY_WEIGHT, 3.0, 1)))))
        assertEquals(FileProblem.Issue.INVALID_VALUE, issue(valid.copy(workouts = valid.workouts.map { it.copy(endedAt = 0) })))
        assertEquals(FileProblem.Issue.INVALID_VALUE, issue(valid.copy(schedule = listOf(BackupScheduleEntry(8, 30)))))
        assertEquals(FileProblem.Issue.INVALID_VALUE, issue(valid.copy(profile = valid.profile!!.copy(heightCm = 20))))
        val zeroSets = valid.plans.map { plan -> plan.copy(days = plan.days.map { day -> day.copy(exercises = day.exercises.map { it.copy(sets = 0) }) }) }
        assertEquals(FileProblem.Issue.INVALID_VALUE, issue(valid.copy(plans = zeroSets)))
    }

    @Test
    fun anEmptyBackupIsValid() {
        assertTrue(decode(BackupCodec.encode(BackupFile())) is Decoded.Ok)
    }

    private val shared = SharedWorkout(
        name = "Push day",
        splitType = SplitType.PUSH_PULL_LEGS,
        days = listOf(
            SharedDay(
                "Push",
                listOf(
                    SharedExercise("EX004", "Bench press", 3, 8, 10, 90),
                    SharedExercise("EX777", "Something new", 3, 30, 30, 60, Measure.SECONDS),
                ),
            ),
        ),
    )

    @Test
    fun aSharedWorkoutLeavesOutExercisesThisAppDoesNotHave() {
        val decoded = BackupCodec.decodeShared(BackupCodec.encode(shared), catalog.exercises) as Decoded.Ok
        assertEquals(1, decoded.value.unknownExercises)
        val draft = decoded.value.toDraft(catalog.exercises)
        assertEquals("Push day", draft.name)
        assertNull("Shared workouts are not tied to a location", draft.locationId)
        val exercise = draft.days.single().exercises.single()
        assertEquals("EX004", exercise.exerciseId)
        assertNull("Target weights are never shared", exercise.targets.targetWeightKg)
    }

    @Test
    fun sharedWorkoutsAreValidated() {
        fun problem(workout: SharedWorkout) = (BackupCodec.decodeShared(BackupCodec.encode(workout), catalog.exercises) as Decoded.Failed).problem

        val allUnknown = shared.copy(days = listOf(SharedDay("X", listOf(SharedExercise("EX777", "", 3, 8, 10, 60)))))
        assertEquals(FileProblem.NoKnownExercises, problem(allUnknown))
        assertEquals(FileProblem.Inconsistent(FileProblem.Issue.INVALID_VALUE), problem(shared.copy(name = " ")))
        assertEquals(FileProblem.Inconsistent(FileProblem.Issue.INVALID_VALUE), problem(shared.copy(days = emptyList())))
        val badReps = shared.copy(days = listOf(SharedDay("X", listOf(SharedExercise("EX004", "", 3, 12, 8, 60)))))
        assertEquals(FileProblem.Inconsistent(FileProblem.Issue.INVALID_VALUE), problem(badReps))
        assertEquals(
            FileProblem.BackupNotSharedWorkout,
            (BackupCodec.decodeShared(BackupCodec.encode(valid), catalog.exercises) as Decoded.Failed).problem,
        )
    }

    @Test
    fun sharedWorkoutsContainNoPrivateFields() {
        val text = BackupCodec.encode(shared)
        listOf("weight", "location", "profile", "startedAt", "schedule").forEach { field ->
            assertFalse("Shared file must not contain $field", text.contains(field, ignoreCase = true))
        }
    }

    @Test
    fun sharedFileNamesAreReadableAndSafe() {
        assertEquals("push-pull-legs-fitbuddy.json", SharedFile("Push / Pull / Legs!", "").fileName)
        assertEquals("workout-fitbuddy.json", SharedFile("💪💪", "").fileName)
    }
}
