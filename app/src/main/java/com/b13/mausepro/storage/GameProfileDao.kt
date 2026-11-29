package com.b13.mausepro.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GameProfileDao {

    @Query("SELECT * FROM game_profiles ORDER BY addedAtEpochMillis DESC")
    fun observeAll(): Flow<List<GameProfileEntity>>

    // IGNORE evita duplicar um jogo já adicionado (regra da seção 5 do prompt mestre).
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: GameProfileEntity)

    @Query("DELETE FROM game_profiles WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}
