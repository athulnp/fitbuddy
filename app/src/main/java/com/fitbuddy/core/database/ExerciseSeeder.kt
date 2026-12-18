package com.fitbuddy.core.database

import androidx.room.withTransaction
import com.fitbuddy.core.database.entity.SeedMetadataEntity
import com.fitbuddy.data.seed.ExerciseSeed
import com.fitbuddy.data.seed.alternativeLinks
import com.fitbuddy.data.seed.equipmentLinks
import com.fitbuddy.data.seed.muscleLinks
import com.fitbuddy.data.seed.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Imports the bundled exercise catalogue the first time the library is opened, and
 * again only when [ExerciseSeed.VERSION] increases. Rows are upserted by stable ID,
 * never deleted, so plans and history keep pointing at valid exercises. The join
 * tables are rebuilt from the seed; equipment links need the equipment catalogue,
 * so that is seeded first.
 */
class ExerciseSeeder(
    private val database: FitBuddyDatabase,
    private val catalogSeeder: CatalogSeeder,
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
                catalogSeeder.ensureSeeded()
                val seed = withContext(Dispatchers.IO) { readSeed() }
                    .let { text -> withContext(Dispatchers.Default) { ExerciseSeed.parse(text) } }
                database.withTransaction {
                    val dao = database.exerciseDao()
                    dao.upsertAll(seed.exercises.map { it.toEntity() })
                    dao.deleteAllMuscles()
                    dao.deleteAllEquipment()
                    dao.deleteAllAlternatives()
                    // Every exercise row exists by now, so alternatives can reference any of them.
                    dao.insertMuscles(seed.exercises.flatMap { it.muscleLinks() })
                    dao.insertEquipment(seed.exercises.flatMap { it.equipmentLinks() })
                    dao.insertAlternatives(seed.exercises.flatMap { it.alternativeLinks() })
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
