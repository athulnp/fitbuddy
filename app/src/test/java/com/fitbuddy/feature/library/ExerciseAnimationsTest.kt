package com.fitbuddy.feature.library

import com.fitbuddy.data.seed.ExerciseSeed
import java.io.File
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the real bundled animation asset, so a bad regeneration fails the build. */
class ExerciseAnimationsTest {

    private val animations = ExerciseAnimations.parse(File("src/main/assets/${ExerciseAnimations.ASSET}").readText())
    private val catalogue = ExerciseSeed.parse(File("src/main/assets/${ExerciseSeed.ASSET}").readText()).exercises

    @Test
    fun `every catalogue exercise can be demonstrated`() {
        val realistic = BundledDemos.parse(File("src/main/assets/${BundledDemos.INDEX}").readText()).keys
        assertEquals(catalogue.map { it.id }.toSet(), animations.keys + realistic)
    }

    @Test
    fun `frames are complete, consistent and loop at a sensible speed`() {
        val jointNumbers = ExerciseAnimations.JOINTS.size * 2
        animations.forEach { (id, animation) ->
            val propNumbers = animation.propTypes.sumOf(ExerciseAnimations::size)
            assertTrue(id, animation.frames.size >= 8)
            assertTrue(id, animation.frames.all { it.size == jointNumbers + propNumbers })
            assertEquals(id, animation.staticTypes.sumOf(ExerciseAnimations::size), animation.staticValues.size)
            assertTrue(id, animation.durationMillis in 500..6_000)
        }
    }

    @Test
    fun `the figure stays in view and on or above the floor`() {
        animations.forEach { (id, animation) ->
            val view = animation.view
            animation.frames.forEach { frame ->
                for (j in ExerciseAnimations.JOINTS.indices) {
                    val x = frame[j * 2]
                    val y = frame[j * 2 + 1]
                    assertTrue("$id joint $j x=$x", x in 0f..view.width)
                    assertTrue("$id joint $j y=$y", y >= view.top && y <= view.floor + 0.01f)
                }
            }
        }
    }

    @Test
    fun `limbs keep their length, so the solver never stretched a bone`() {
        // Upper arm 15, forearm 14, thigh 19, shin 19 in the generator; resting a joint on the floor may shorten one a little.
        val bones = listOf(1 to 3 to 15f, 3 to 4 to 14f, 1 to 5 to 15f, 5 to 6 to 14f, 2 to 7 to 19f, 7 to 8 to 19f, 2 to 9 to 19f, 9 to 10 to 19f)
        animations.forEach { (id, animation) ->
            animation.frames.forEach { frame ->
                bones.forEach { (pair, length) ->
                    val (a, b) = pair
                    val d = hypot(frame[a * 2] - frame[b * 2], frame[a * 2 + 1] - frame[b * 2 + 1])
                    assertTrue("$id bone $a-$b is $d", d <= length + 0.2f && d >= length - 5f)
                }
            }
        }
    }
}
