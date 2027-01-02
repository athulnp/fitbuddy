package com.fitbuddy.feature.library

import com.fitbuddy.domain.model.MuscleGroup
import kotlin.math.hypot

enum class BodySide { FRONT, BACK }

/** A closed curve through its corner points, kept as x0, y0, x1, y1, ... */
class Outline(val points: FloatArray) {
    val size: Int get() = points.size / 2
    fun x(i: Int) = points[Math.floorMod(i, size) * 2]
    fun y(i: Int) = points[Math.floorMod(i, size) * 2 + 1]

    fun contains(x: Float, y: Float): Boolean {
        var inside = false
        for (i in 0 until size) {
            val crosses = (y(i) > y) != (y(i - 1) > y)
            if (crosses && x < (x(i - 1) - x(i)) * (y - y(i)) / (y(i - 1) - y(i)) + x(i)) inside = !inside
        }
        return inside
    }

    /** How far a point is from the edge. */
    fun distance(x: Float, y: Float): Float = (0 until size).minOf { i ->
        val dx = x(i + 1) - x(i)
        val dy = y(i + 1) - y(i)
        val length = dx * dx + dy * dy
        val t = if (length == 0f) 0f else (((x - x(i)) * dx + (y - y(i)) * dy) / length).coerceIn(0f, 1f)
        hypot(x - (x(i) + t * dx), y - (y(i) + t * dy))
    }

    fun mirrored() = Outline(FloatArray(points.size) { if (it % 2 == 0) BodyFigure.WIDTH - points[it] else points[it] })

    companion object {
        fun parse(text: String) = Outline(
            text.split(' ').flatMap { point -> point.split(',').map(String::toFloat) }.toFloatArray(),
        )
    }
}

/** The figure of the body map without any drawing, so finding the muscle under a finger can be tested off the device. */
object BodyFigure {
    const val WIDTH = 824f
    const val HEIGHT = 1832f

    val outline: Outline by lazy { Outline.parse(BODY_OUTLINE) }
    private val front by lazy { FRONT_MUSCLES.mapValues { (_, shapes) -> shapes.both() } }
    private val back by lazy { BACK_MUSCLES.mapValues { (_, shapes) -> shapes.both() } }
    private val frontDetails by lazy { FRONT_DETAILS.both() }

    fun muscles(side: BodySide): Map<MuscleGroup, List<Outline>> = if (side == BodySide.FRONT) front else back

    fun details(side: BodySide): List<Outline> = if (side == BodySide.FRONT) frontDetails else emptyList()

    /** The muscle at a point of the figure; just beside one, within [reach], the nearest counts. */
    fun muscleAt(side: BodySide, x: Float, y: Float, reach: Float = 0f): MuscleGroup? {
        val muscles = muscles(side)
        muscles.entries.firstOrNull { (_, shapes) -> shapes.any { it.contains(x, y) } }?.let { return it.key }
        return muscles.minByOrNull { (_, shapes) -> shapes.minOf { it.distance(x, y) } }
            ?.takeIf { (_, shapes) -> shapes.minOf { it.distance(x, y) } <= reach }?.key
    }

    /** The side that shows a muscle best. */
    fun bestSide(muscle: MuscleGroup): BodySide = when (muscle) {
        MuscleGroup.BACK, MuscleGroup.TRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES -> BodySide.BACK
        else -> BodySide.FRONT
    }

    private fun List<String>.both() = map(Outline::parse).flatMap { listOf(it, it.mirrored()) }
}
