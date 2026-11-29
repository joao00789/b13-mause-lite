package com.b13.mausepro.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Representa um jogo adicionado à biblioteca do B13. Na V1 guarda só o
 * identificador do pacote e o nome; as colunas de mapeamento (marcadores,
 * sensibilidade, etc.) entram na V3, sem precisar migrar a chave primária.
 */
@Entity(tableName = "game_profiles")
data class GameProfileEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val addedAtEpochMillis: Long,
)
