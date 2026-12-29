package com.fitbuddy.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.fitbuddy.core.database.dao.BackupDao
import com.fitbuddy.core.database.dao.CatalogDao
import com.fitbuddy.core.database.dao.ExerciseDao
import com.fitbuddy.core.database.dao.LocationDao
import com.fitbuddy.core.database.dao.ProgressDao
import com.fitbuddy.core.database.dao.UserProfileDao
import com.fitbuddy.core.database.dao.WorkoutPlanDao
import com.fitbuddy.core.database.dao.WorkoutSessionDao
import com.fitbuddy.core.database.entity.EquipmentEntity
import com.fitbuddy.core.database.entity.ExerciseAlternativeEntity
import com.fitbuddy.core.database.entity.ExerciseEntity
import com.fitbuddy.core.database.entity.ExerciseEquipmentEntity
import com.fitbuddy.core.database.entity.ExerciseMuscleEntity
import com.fitbuddy.core.database.entity.FitnessGoalEntity
import com.fitbuddy.core.database.entity.MeasurementEntity
import com.fitbuddy.core.database.entity.PersonalRecordEntity
import com.fitbuddy.core.database.entity.SeedMetadataEntity
import com.fitbuddy.core.database.entity.UserEquipmentEntity
import com.fitbuddy.core.database.entity.UserFitnessGoalEntity
import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.core.database.entity.WorkoutDayEntity
import com.fitbuddy.core.database.entity.WorkoutExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutLocationEntity
import com.fitbuddy.core.database.entity.WorkoutPlanEntity
import com.fitbuddy.core.database.entity.WorkoutScheduleEntity
import com.fitbuddy.core.database.entity.WorkoutSessionEntity
import com.fitbuddy.core.database.entity.WorkoutSessionExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutSetEntity

/**
 * Local source of truth. Every schema change bumps the version and ships with a
 * migration (an AutoMigration when Room can derive it) and a migration test.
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
        ExerciseEntity::class,
        ExerciseMuscleEntity::class,
        ExerciseEquipmentEntity::class,
        ExerciseAlternativeEntity::class,
        WorkoutPlanEntity::class,
        WorkoutDayEntity::class,
        WorkoutExerciseEntity::class,
        WorkoutScheduleEntity::class,
        WorkoutSessionEntity::class,
        WorkoutSessionExerciseEntity::class,
        WorkoutSetEntity::class,
        PersonalRecordEntity::class,
        MeasurementEntity::class,
    ],
    version = 6,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = Migration3To4::class),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
)
@TypeConverters(Converters::class)
abstract class FitBuddyDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun catalogDao(): CatalogDao
    abstract fun locationDao(): LocationDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutPlanDao(): WorkoutPlanDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun progressDao(): ProgressDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "fitbuddy.db"

        // Room opens the file lazily on the first query, so building it costs nothing at startup.
        fun build(context: Context): FitBuddyDatabase =
            Room.databaseBuilder(context, FitBuddyDatabase::class.java, NAME).build()
    }
}
