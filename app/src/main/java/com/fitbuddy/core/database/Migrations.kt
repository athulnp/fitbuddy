package com.fitbuddy.core.database

import androidx.room.DeleteColumn
import androidx.room.migration.AutoMigrationSpec
import com.fitbuddy.data.seed.ExerciseSeed

/**
 * Version 4 moves exercise muscles, equipment and alternatives from list columns
 * into join tables. The columns only held catalogue data, so they are dropped
 * rather than copied: [ExerciseSeed.VERSION] went up with this change, and the
 * seeder refills the new tables before the library or planner reads exercises.
 */
@DeleteColumn(tableName = "exercise", columnName = "primary_muscles")
@DeleteColumn(tableName = "exercise", columnName = "secondary_muscles")
@DeleteColumn(tableName = "exercise", columnName = "equipment_ids")
@DeleteColumn(tableName = "exercise", columnName = "alternative_ids")
class Migration3To4 : AutoMigrationSpec
