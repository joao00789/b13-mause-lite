package com.b13.mausepro.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [GameProfileEntity::class, MarkerEntity::class],
    version = 3, // v3 (V6): adiciona MarkerEntity.sensitivity
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun gameProfileDao(): GameProfileDao
    abstract fun markerDao(): MarkerDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "b13_mause_pro.db",
                )
                    // Projeto ainda em desenvolvimento (V1-V7): sem usuários em
                    // produção ainda, então uma migração destrutiva é aceitável
                    // por ora. Antes de publicar de verdade, isso deve virar
                    // uma Migration real para não apagar os mapas dos usuários.
                    .fallbackToDestructiveMigration()
                    .build().also { instance = it }
            }
    }
}
