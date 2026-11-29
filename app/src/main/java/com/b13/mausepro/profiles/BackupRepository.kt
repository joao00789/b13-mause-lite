package com.b13.mausepro.profiles

import com.b13.mausepro.storage.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Liga o banco (Room) ao formato de arquivo (seção 14). */
class BackupRepository(private val database: AppDatabase) {

    suspend fun exportGame(packageName: String): String = withContext(Dispatchers.IO) {
        val profile = database.gameProfileDao().observeAll().first()
            .firstOrNull { it.packageName == packageName }
            ?: throw IllegalArgumentException("Jogo não encontrado na biblioteca: $packageName")
        val markers = database.markerDao().getForGame(packageName)
        ProfileIO.exportProfile(profile, markers)
    }

    suspend fun exportFullBackup(): String = withContext(Dispatchers.IO) {
        val profiles = database.gameProfileDao().observeAll().first()
        val parsed = profiles.map { profile ->
            ParsedProfile(profile, database.markerDao().getForGame(profile.packageName))
        }
        ProfileIO.exportBackup(parsed)
    }

    /** Importa um único perfil (seção 14): substitui os marcadores se o jogo já existir. */
    suspend fun importProfile(json: String): ParsedProfile = withContext(Dispatchers.IO) {
        val parsed = ProfileIO.parseProfile(json)
        applyParsedProfile(parsed)
        parsed
    }

    suspend fun importBackup(json: String): List<ParsedProfile> = withContext(Dispatchers.IO) {
        val parsedProfiles = ProfileIO.parseBackup(json)
        parsedProfiles.forEach { applyParsedProfile(it) }
        parsedProfiles
    }

    private suspend fun applyParsedProfile(parsed: ParsedProfile) {
        database.gameProfileDao().insert(parsed.profile)
        database.markerDao().replaceAllForGame(parsed.profile.packageName, parsed.markers)
    }
}
