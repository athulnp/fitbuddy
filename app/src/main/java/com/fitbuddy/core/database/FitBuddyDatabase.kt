package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.fitbuddy.core.database.dao.CatalogDao
import com.fitbuddy.core.database.dao.LocationDao
import com.fitbuddy.core.database.dao.UserProfileDao
import com.fitbuddy.core.database.entity.EquipmentEntity
import com.fitbuddy.core.database.entity.FitnessGoalEntity
import com.fitbuddy.core.database.entity.SeedMetadataEntity
import com.fitbuddy.core.database.entity.UserEquipmentEntity
import com.fitbuddy.core.database.entity.UserFitnessGoalEntity
import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.core.database.entity.WorkoutLocationEntity

/**
 * Local source of truth. The schema stays at version 1 until the first build is
 * shared with friends; from then on every change ships with a tested Migration.
 */
@Database(
    entities = [
        UserProfileEntity::class,
        FitnessGoalEntity::class,
        UserFitnessGoalEntity::class,
        EquipmentEntity::class,
        WorkoutLocationEntity::class,
        UserEquipmentEntity::class,
        SeedMetadataEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class FitBuddyDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun catalogDao(): CatalogDao
    abstract fun locationDao(): LocationDao

    companion object {
        const val NAME = "fitbuddy.db"

        // Room opens the file lazily on the first query, so building it costs nothing at startup.
        fun build(context: Context): FitBuddyDatabase =
            Room.databaseBuilder(context, FitBuddyDatabase::class.java, NAME).build()
    }
}
