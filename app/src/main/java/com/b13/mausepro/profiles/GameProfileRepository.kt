package com.b13.mausepro.profiles

import com.b13.mausepro.storage.GameProfileDao
import com.b13.mausepro.storage.GameProfileEntity
import kotlinx.coroutines.flow.Flow

class GameProfileRepository(private val dao: GameProfileDao) {

    fun observeConfiguredPackages(): Flow<List<GameProfileEntity>> = dao.observeAll()

    suspend fun addGame(packageName: String, appName: String) {
        dao.insert(
            GameProfileEntity(
                packageName = packageName,
                appName = appName,
                addedAtEpochMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun removeGame(packageName: String) {
        dao.deleteByPackage(packageName)
    }
}
