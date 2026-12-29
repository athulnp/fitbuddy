package com.fitbuddy.feature.library

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the real bundled files, so a bad rebuild of the demonstrations fails the build. */
class BundledDemosTest {

    private val assets = File("src/main/assets")
    private val demos = BundledDemos.parse(File(assets, BundledDemos.INDEX).readText())

    @Test
    fun `every demonstration shows something and its files exist`() {
        demos.forEach { (id, demo) ->
            assertTrue(id, demo.clip || demo.drawings >= 2)
            expectedFiles(id, demo).forEach { assertTrue(it, File(assets, it).length() > 0) }
        }
    }

    @Test
    fun `no unused files are shipped`() {
        val expected = demos.flatMap { (id, demo) -> expectedFiles(id, demo) }.toSet() + BundledDemos.INDEX
        val actual = File(assets, BundledDemos.FOLDER).walk().filter { it.isFile }.map { it.relativeTo(assets).invariantSeparatorsPath }.toSet()
        assertEquals(expected, actual)
    }

    @Test
    fun `the demonstrations stay small enough to ship`() {
        val files = File(assets, BundledDemos.FOLDER).walk().filter { it.isFile }.toList()
        assertTrue(files.all { it.length() < 600_000 })
        assertTrue(files.sumOf { it.length() } < 30_000_000)
    }

    private fun expectedFiles(id: String, demo: BundledDemo): List<String> =
        List(demo.drawings) { BundledDemos.drawingPath(id, it) } + BundledDemos.thumbPath(id) +
            if (demo.clip) listOf(BundledDemos.clipPath(id)) else emptyList()
}
