package com.b13.mausepro.storage

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MarkerDao {

    @Query("SELECT * FROM markers WHERE gamePackageName = :packageName")
    fun observeForGame(packageName: String): Flow<List<MarkerEntity>>

    @Query("SELECT * FROM markers WHERE gamePackageName = :packageName")
    suspend fun getForGame(packageName: String): List<MarkerEntity>

    @Insert
    suspend fun insert(marker: MarkerEntity): Long

    @Update
    suspend fun update(marker: MarkerEntity)

    @Delete
    suspend fun delete(marker: MarkerEntity)

    @Query("DELETE FROM markers WHERE gamePackageName = :packageName")
    suspend fun deleteAllForGame(packageName: String)

    // Usado para RESTAURAR MAPA (seção 6): apaga tudo e insere de novo em bloco.
    @Transaction
    suspend fun replaceAllForGame(packageName: String, markers: List<MarkerEntity>) {
        deleteAllForGame(packageName)
        markers.forEach { insert(it) }
    }
}
