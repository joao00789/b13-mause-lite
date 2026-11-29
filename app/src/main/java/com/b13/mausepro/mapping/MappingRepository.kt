package com.b13.mausepro.mapping

import com.b13.mausepro.storage.MarkerDao
import com.b13.mausepro.storage.MarkerEntity
import kotlinx.coroutines.flow.Flow

class MappingRepository(private val dao: MarkerDao) {

    fun observeMarkers(gamePackageName: String): Flow<List<MarkerEntity>> =
        dao.observeForGame(gamePackageName)

    suspend fun addMarker(
        gamePackageName: String,
        normalizedX: Float,
        normalizedY: Float,
        controlType: ControlType = ControlType.SIMPLE_BUTTON,
    ): Long = dao.insert(
        MarkerEntity(
            gamePackageName = gamePackageName,
            controlType = controlType.name,
            normalizedX = normalizedX,
            normalizedY = normalizedY,
        )
    )

    suspend fun updateMarker(marker: MarkerEntity) = dao.update(marker)

    suspend fun deleteMarker(marker: MarkerEntity) = dao.delete(marker)

    /** RESTAURAR MAPA (seção 6): descarta tudo e volta ao estado salvo. */
    suspend fun restore(gamePackageName: String): List<MarkerEntity> =
        dao.getForGame(gamePackageName)

    suspend fun saveAll(gamePackageName: String, markers: List<MarkerEntity>) =
        dao.replaceAllForGame(gamePackageName, markers)
}
