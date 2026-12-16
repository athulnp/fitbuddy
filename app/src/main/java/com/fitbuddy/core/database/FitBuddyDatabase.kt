package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.fitbuddy.core.database.dao.UserProfileDao
import com.fitbuddy.core.database.entity.UserProfileEntity

/**
 * Local source of truth. The schema stays at version 1 until the first build is
 * shared with friends; from then on every change ships with a tested Migration.
 */
@Database(
    entities = [UserProfileEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class FitBuddyDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao

    companion object {
        const val NAME = "fitbuddy.db"

        // Room opens the file lazily on the first query, so building it costs nothing at startup.
        fun build(context: Context): FitBuddyDatabase =
            Room.databaseBuilder(context, FitBuddyDatabase::class.java, NAME).build()
    }
}
