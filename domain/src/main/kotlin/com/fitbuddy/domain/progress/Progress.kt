package com.fitbuddy.domain.progress

import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.MuscleGroup
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

// ---------------------------------------------------------------- Personal records

enum class RecordType {
    /** Heaviest weight lifted for at least one rep. */
    HEAVIEST_WEIGHT,

    /** Most reps × weight in a single set. */
    BEST_SET_VOLUME,

    /** Most reps in one set without added weight. */
    MOST_REPS,

    /** Longest set for a timed exercise, in seconds. */
    LONGEST_HOLD,
}

/** One completed set, as far as records are concerned. [amount] is reps, or seconds when timed. */
data class SetPerformance(val amount: Int, val weightKg: Double?, val measure: Measure)

/** A record set in a finished workout. The exercise name is a snapshot, like the rest of history. */
data class PersonalRecord(
    val id: Long,
    val exerciseId: String,
    val exerciseName: String,
    val type: RecordType,
    val value: Double,
    val sessionId: Long,
    val achievedAt: Long,
)

object PersonalRecords {

    fun best(type: RecordType, sets: List<SetPerformance>): Double? {
        val values = sets.mapNotNull { set ->
            val weight = set.weightKg?.takeIf { it > 0 }
            when (type) {
                RecordType.HEAVIEST_WEIGHT -> weight.takeIf { set.measure == Measure.REPS && set.amount > 0 }
                RecordType.BEST_SET_VOLUME -> weight?.let { it * set.amount }.takeIf { set.measure == Measure.REPS }
                RecordType.MOST_REPS -> set.amount.toDouble().takeIf { set.measure == Measure.REPS && weight == null }
                RecordType.LONGEST_HOLD -> set.amount.toDouble().takeIf { set.measure == Measure.SECONDS }
            }
        }
        return values.maxOrNull()
    }

    /**
     * Records beaten in [current] compared with everything before it. The first time an
     * exercise is logged sets the baseline; it is not reported as a record.
     */
    fun newRecords(previous: List<SetPerformance>, current: List<SetPerformance>): List<Pair<RecordType, Double>> =
        RecordType.entries.mapNotNull { type ->
            val now = best(type, current) ?: return@mapNotNull null
            val before = best(type, previous) ?: return@mapNotNull null
            if (now > before + EPSILON) type to now else null
        }

    private const val EPSILON = 1e-6
}

// ---------------------------------------------------------------- Workout summaries

/** A finished workout, condensed for history lists and summaries. */
data class SessionStats(
    val sessionId: Long,
    val startedAt: Long,
    val durationMillis: Long,
    val title: String?,
    val completedSets: Int,
    val exercises: Int,
    val volumeKg: Double,
)

data class PeriodSummary(val workouts: Int, val sets: Int, val durationMillis: Long, val volumeKg: Double) {
    companion object {
        val EMPTY = PeriodSummary(0, 0, 0, 0.0)
    }
}

data class WeekCount(val weekStart: LocalDate, val workouts: Int)

data class ProgressPoint(val date: LocalDate, val value: Double, val sessionId: Long)

/** How a series is measured; decides what "better" means and how values are shown. */
enum class SeriesKind { WEIGHT_KG, REPS, SECONDS }

data class ExerciseSeries(val kind: SeriesKind, val points: List<ProgressPoint>)

/** Completed sets of one exercise in one finished workout. */
data class ExerciseSession(val sessionId: Long, val startedAt: Long, val exerciseName: String, val sets: List<SetPerformance>)

/** How many sets of one exercise were completed in one finished workout. */
data class TrainedExercise(val exerciseId: String, val startedAt: Long, val sets: Int)

/** What a week of training reached: completed sets per main muscle, and the muscles that only helped. */
data class MuscleWeek(val sets: Map<MuscleGroup, Int> = emptyMap(), val helping: Set<MuscleGroup> = emptySet()) {
    val isEmpty: Boolean get() = sets.isEmpty()

    /** A full-body exercise reaches every muscle, so then nothing is missing. */
    val missing: List<MuscleGroup>
        get() = if (MuscleGroup.FULL_BODY in sets || MuscleGroup.FULL_BODY in helping) emptyList()
        else MuscleGroup.entries.filter { it != MuscleGroup.FULL_BODY && it !in sets && it !in helping }
}

object ProgressMath {

    fun date(epochMillis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Workouts that started in [from, toExclusive). */
    fun summary(sessions: List<SessionStats>, from: LocalDate, toExclusive: LocalDate, zone: ZoneId): PeriodSummary {
        val inRange = sessions.filter { date(it.startedAt, zone).let { day -> !day.isBefore(from) && day.isBefore(toExclusive) } }
        return PeriodSummary(
            workouts = inRange.size,
            sets = inRange.sumOf { it.completedSets },
            durationMillis = inRange.sumOf { it.durationMillis },
            volumeKg = inRange.sumOf { it.volumeKg },
        )
    }

    fun week(sessions: List<SessionStats>, today: LocalDate, zone: ZoneId, weeksAgo: Long = 0): PeriodSummary {
        val start = weekStart(today).minusWeeks(weeksAgo)
        return summary(sessions, start, start.plusWeeks(1), zone)
    }

    /** The muscles trained in the week of [today]. Exercises no longer in the [catalog] are left out. */
    fun muscleWeek(trained: List<TrainedExercise>, catalog: List<Exercise>, today: LocalDate, zone: ZoneId): MuscleWeek {
        val start = weekStart(today)
        val byId = catalog.associateBy { it.id }
        val week = trained.filter { weekStart(date(it.startedAt, zone)) == start }.mapNotNull { done -> byId[done.exerciseId]?.let { it to done.sets } }
        val sets = week.flatMap { (exercise, count) -> exercise.primaryMuscles.map { it to count } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, counts) -> counts.sum() }
        return MuscleWeek(sets, week.flatMap { it.first.secondaryMuscles }.toSet() - sets.keys)
    }

    fun month(sessions: List<SessionStats>, month: YearMonth, zone: ZoneId): PeriodSummary =
        summary(sessions, month.atDay(1), month.plusMonths(1).atDay(1), zone)

    /** Workouts per week for the last [weeks] weeks, oldest first, including empty weeks. */
    fun weeklyCounts(sessions: List<SessionStats>, today: LocalDate, zone: ZoneId, weeks: Int = 8): List<WeekCount> {
        val byWeek = sessions.groupingBy { weekStart(date(it.startedAt, zone)) }.eachCount()
        val current = weekStart(today)
        return (weeks - 1 downTo 0).map { ago ->
            val start = current.minusWeeks(ago.toLong())
            WeekCount(start, byWeek[start] ?: 0)
        }
    }

    fun workoutDays(sessions: List<SessionStats>, month: YearMonth, zone: ZoneId): Set<LocalDate> =
        sessions.map { date(it.startedAt, zone) }.filter { YearMonth.from(it) == month }.toSet()

    /**
     * One point per workout, oldest first: the heaviest weight when the exercise was
     * done with weight, otherwise the best reps or seconds.
     */
    fun series(history: List<ExerciseSession>, zone: ZoneId): ExerciseSeries {
        val all = history.flatMap { it.sets }
        val kind = when {
            all.any { it.measure == Measure.SECONDS } -> SeriesKind.SECONDS
            all.any { (it.weightKg ?: 0.0) > 0 } -> SeriesKind.WEIGHT_KG
            else -> SeriesKind.REPS
        }
        val points = history.sortedBy { it.startedAt }.mapNotNull { session ->
            val value = when (kind) {
                SeriesKind.WEIGHT_KG -> session.sets.mapNotNull { it.weightKg?.takeIf { w -> w > 0 } }.maxOrNull()
                SeriesKind.REPS, SeriesKind.SECONDS -> session.sets.maxOfOrNull { it.amount.toDouble() }
            } ?: return@mapNotNull null
            ProgressPoint(date(session.startedAt, zone), value, session.sessionId)
        }
        return ExerciseSeries(kind, points)
    }

    /** Latest value minus the one before; null with fewer than two points. */
    fun changeSinceLast(series: ExerciseSeries): Double? {
        val points = series.points
        if (points.size < 2) return null
        return points.last().value - points[points.size - 2].value
    }
}

// ---------------------------------------------------------------- Body measurements

enum class MeasurementUnit { KG, PERCENT, CM }

enum class MeasurementType(val unit: MeasurementUnit, val range: ClosedFloatingPointRange<Double>) {
    BODY_WEIGHT(MeasurementUnit.KG, 20.0..400.0),
    BODY_FAT(MeasurementUnit.PERCENT, 2.0..70.0),
    WAIST(MeasurementUnit.CM, 30.0..250.0),
    CHEST(MeasurementUnit.CM, 40.0..250.0),
    HIPS(MeasurementUnit.CM, 40.0..250.0),
    ARM(MeasurementUnit.CM, 10.0..80.0),
    THIGH(MeasurementUnit.CM, 20.0..120.0),
}

/** Stored in kg, percent or cm; [measuredAt] is epoch millis. */
data class Measurement(val id: Long, val type: MeasurementType, val value: Double, val measuredAt: Long)

object MeasurementRules {
    fun isValid(type: MeasurementType, value: Double): Boolean = value in type.range
}
