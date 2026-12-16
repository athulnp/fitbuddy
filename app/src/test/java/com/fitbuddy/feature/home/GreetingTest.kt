package com.fitbuddy.feature.home

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {

    @Test
    fun `morning runs from 5am until just before noon`() {
        assertEquals(Greeting.MORNING, greetingFor(LocalTime.of(5, 0)))
        assertEquals(Greeting.MORNING, greetingFor(LocalTime.of(11, 59)))
    }

    @Test
    fun `afternoon runs from noon until just before 5pm`() {
        assertEquals(Greeting.AFTERNOON, greetingFor(LocalTime.of(12, 0)))
        assertEquals(Greeting.AFTERNOON, greetingFor(LocalTime.of(16, 59)))
    }

    @Test
    fun `evening covers late night and early morning`() {
        assertEquals(Greeting.EVENING, greetingFor(LocalTime.of(17, 0)))
        assertEquals(Greeting.EVENING, greetingFor(LocalTime.of(0, 30)))
        assertEquals(Greeting.EVENING, greetingFor(LocalTime.of(4, 59)))
    }
}
