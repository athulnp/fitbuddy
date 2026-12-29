package com.fitbuddy.core.database

import androidx.room.withTransaction
import com.fitbuddy.core.database.entity.EquipmentEntity
import com.fitbuddy.core.database.entity.FitnessGoalEntity
import com.fitbuddy.core.database.entity.SeedMetadataEntity
import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.FitnessGoal
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Inserts reference data the first time it is needed instead of at startup.
 * Idempotent: rows are upserted by stable ID and the seed version is recorded in
 * the same transaction, so an interrupted seed simply runs again.
 */
class CatalogSeeder(private val database: FitBuddyDatabase) {
    private val mutex = Mutex()

    @Volatile
    private var seeded = false

    suspend fun ensureSeeded() {
        if (seeded) return
        mutex.withLock {
            if (seeded) return
            val dao = database.catalogDao()
            val installed = dao.seedVersion(KEY)
            if ((installed ?: 0) < EquipmentCatalog.VERSION) {
                database.withTransaction {
                    dao.upsertEquipment(
                        EquipmentCatalog.all.mapIndexed { index, item ->
                            EquipmentEntity(item.id, item.name, item.category, sortOrder = index)
                        },
                    )
                    if (installed == 1) {
                        val added = EquipmentCatalog.addedInVersion2
                        dao.addToFullyEquippedGyms(added, fullCount = EquipmentCatalog.configurable.count { it.id !in added })
                    }
                    dao.upsertGoals(FitnessGoal.entries.map { FitnessGoalEntity(it.name, it.ordinal) })
                    dao.setSeedVersion(SeedMetadataEntity(KEY, EquipmentCatalog.VERSION))
                }
            }
            seeded = true
        }
    }

    private companion object {
        const val KEY = "equipment_and_goals"
    }
}
