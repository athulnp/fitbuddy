package com.fitbuddy.core.database

import androidx.room.TypeConverter
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup

/**
 * Small enum sets are stored as comma-separated names. Unknown names (from a
 * newer backup, say) are dropped rather than crashing.
 */
class Converters {
    @TypeConverter
    fun movementsToString(value: Set<MovementPattern>): String = value.joinNames()

    @TypeConverter
    fun stringToMovements(value: String): Set<MovementPattern> = value.parseNames(MovementPattern.entries)

    @TypeConverter
    fun musclesToString(value: Set<MuscleGroup>): String = value.joinNames()

    @TypeConverter
    fun stringToMuscles(value: String): Set<MuscleGroup> = value.parseNames(MuscleGroup.entries)

    @TypeConverter
    fun idsToString(value: Set<String>): String = value.sorted().joinToString(",")

    @TypeConverter
    fun stringToIds(value: String): Set<String> = value.split(',').filter { it.isNotEmpty() }.toSet()

    // Text lists can contain commas, so they use the ASCII unit separator.
    @TypeConverter
    fun textListToString(value: List<String>): String = value.joinToString(UNIT_SEPARATOR)

    @TypeConverter
    fun stringToTextList(value: String): List<String> = value.split(UNIT_SEPARATOR).filter { it.isNotEmpty() }

    private fun Set<Enum<*>>.joinNames(): String = map { it.name }.sorted().joinToString(",")

    private fun <E : Enum<E>> String.parseNames(entries: List<E>): Set<E> =
        split(',').mapNotNull { name -> entries.firstOrNull { it.name == name } }.toSet()

    private companion object {
        const val UNIT_SEPARATOR = "\u001F"
    }
}
