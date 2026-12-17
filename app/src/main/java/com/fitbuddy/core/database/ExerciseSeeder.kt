package com.fitbuddy.core.database

import androidx.room.withTransaction
import com.fitbuddy.core.database.entity.SeedMetadataEntity
import com.fitbuddy.data.seed.ExerciseSeed
import com.fitbuddy.data.seed.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Imports the bundled exercise catalogue the first time the library is opened, and
 * again only when [ExerciseSeed.VERSION] increases. Rows are upserted by stable ID,
 * never deleted, so plans and history keep pointing at valid exercises.
 */
class ExerciseSeeder(
    private val database: FitBuddyDatabase,
    private val readSeed: suspend () -> String,
) {
    private val mutex = Mutex()

    @Volatile
    private var seeded = false

    suspend fun ensureSeeded() {
        if (seeded) return
        mutex.withLock {
            if (seeded) return
            val catalogDao = database.catalogDao()
            if ((catalogDao.seedVersion(KEY) ?: 0) < ExerciseSeed.VERSION) {
                val seed = withContext(Dispatchers.IO) { readSeed() }
                    .let { text -> withContext(Dispatchers.Default) { ExerciseSeed.parse(text) } }
                database.withTransaction {
                    database.exerciseDao().upsertAll(seed.exercises.map { it.toEntity() })
                    catalogDao.setSeedVersion(SeedMetadataEntity(KEY, seed.version))
                }
            }
            seeded = true
        }
    }

    private companion object {
        const val KEY = "exercises"
    }
}
