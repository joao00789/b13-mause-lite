package com.b13.mausepro.storage

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Um marcador/controle do editor de mapeamento (seções 6, 7 e 9 do prompt
 * mestre). Coordenadas sempre normalizadas entre 0 e 1 (seção 13), para se
 * adaptar a qualquer resolução/proporção de tela.
 */
@Entity(
    tableName = "markers",
    foreignKeys = [
        ForeignKey(
            entity = GameProfileEntity::class,
            parentColumns = ["packageName"],
            childColumns = ["gamePackageName"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [androidx.room.Index("gamePackageName")],
)
data class MarkerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "gamePackageName") val gamePackageName: String,
    val controlType: String, // nome do enum ControlType
    val normalizedX: Float,
    val normalizedY: Float,
    val sizeDp: Float = 48f,
    val opacity: Float = 0.85f,
    val label: String = "",
    val androidKeyCode: Int? = null,
    // Usado só pelo ControlType.CAMERA (seção 9): multiplica o deslocamento
    // do dedo antes de repassar o movimento ao jogo.
    val sensitivity: Float = 1f,
)
