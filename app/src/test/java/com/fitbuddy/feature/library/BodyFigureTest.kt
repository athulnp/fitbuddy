package com.fitbuddy.feature.library

import com.fitbuddy.domain.model.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyFigureTest {

    private fun centre(shape: Outline): Pair<Float, Float> =
        (0 until shape.size).map(shape::x).average().toFloat() to (0 until shape.size).map(shape::y).average().toFloat()

    @Test
    fun `every muscle group is on the map, on the side said to show it best`() {
        (MuscleGroup.entries - MuscleGroup.FULL_BODY).forEach {
            assertTrue("$it", it in BodyFigure.muscles(BodyFigure.bestSide(it)))
        }
    }

    @Test
    fun `a tap finds the muscle under it on both halves of the body`() {
        assertEquals(MuscleGroup.CHEST, BodyFigure.muscleAt(BodySide.FRONT, 320f, 430f))
        assertEquals(MuscleGroup.CHEST, BodyFigure.muscleAt(BodySide.FRONT, BodyFigure.WIDTH - 320f, 430f))
        assertEquals(MuscleGroup.GLUTES, BodyFigure.muscleAt(BodySide.BACK, 330f, 830f))
    }

    @Test
    fun `muscles do not cover each other and stay inside the body`() {
        BodySide.entries.forEach { side ->
            BodyFigure.muscles(side).forEach { (muscle, shapes) ->
                shapes.forEach { shape ->
                    val (x, y) = centre(shape)
                    if (shape.contains(x, y)) assertEquals("$side $muscle", muscle, BodyFigure.muscleAt(side, x, y))
                    (0 until shape.size).forEach { i ->
                        val (cx, cy) = shape.x(i) to shape.y(i)
                        assertTrue("$side $muscle at $cx,$cy", BodyFigure.outline.contains(cx, cy) || BodyFigure.outline.distance(cx, cy) < 4f)
                    }
                }
            }
        }
    }

    @Test
    fun `a tap just beside a muscle counts, one on the head does not`() {
        assertNull(BodyFigure.muscleAt(BodySide.FRONT, 412f, 100f, reach = 40f))
        val calf = BodyFigure.muscles(BodySide.FRONT).getValue(MuscleGroup.CALVES).first()
        assertNull(BodyFigure.muscleAt(BodySide.FRONT, calf.x(0) - 300f, calf.y(0), reach = 40f))
        val left = (0 until calf.size).minBy(calf::x)
        assertEquals(MuscleGroup.CALVES, BodyFigure.muscleAt(BodySide.FRONT, calf.x(left) - 15f, calf.y(left), reach = 40f))
    }
}
