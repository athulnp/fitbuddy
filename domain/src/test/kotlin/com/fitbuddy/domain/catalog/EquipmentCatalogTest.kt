package com.fitbuddy.domain.catalog

import com.fitbuddy.domain.model.EquipmentCategory
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.WorkoutLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EquipmentCatalogTest {

    private val ids = EquipmentCatalog.all.map { it.id }

    @Test
    fun `equipment ids are unique`() {
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `every category from the catalogue spec has equipment`() {
        val categories = EquipmentCatalog.all.map { it.category }.toSet()
        assertEquals(EquipmentCategory.entries.toSet(), categories)
    }

    @Test
    fun `location presets only reference known configurable equipment`() {
        val configurable = EquipmentCatalog.configurable.map { it.id }.toSet()
        LocationType.entries.forEach { type ->
            assertTrue(type.name, configurable.containsAll(EquipmentCatalog.defaultEquipmentFor(type)))
        }
    }

    @Test
    fun `bodyweight is not configurable but is always available`() {
        assertFalse(EquipmentCatalog.configurable.any { it.id == EquipmentCatalog.BODYWEIGHT })
        val outdoor = WorkoutLocation(1, LocationType.OUTDOOR, "Park", emptySet())
        assertEquals(setOf(EquipmentCatalog.BODYWEIGHT), outdoor.availableEquipmentIds)
    }

    @Test
    fun `outdoor and custom locations start with no equipment`() {
        assertTrue(EquipmentCatalog.defaultEquipmentFor(LocationType.OUTDOOR).isEmpty())
        assertTrue(EquipmentCatalog.defaultEquipmentFor(LocationType.CUSTOM).isEmpty())
    }
}
