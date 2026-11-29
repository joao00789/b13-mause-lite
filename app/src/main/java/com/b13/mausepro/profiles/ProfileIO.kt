package com.b13.mausepro.profiles

import com.b13.mausepro.storage.GameProfileEntity
import com.b13.mausepro.storage.MarkerEntity
import org.json.JSONArray
import org.json.JSONObject

/** Um perfil completo (jogo + seus marcadores) pronto para salvar/restaurar. */
data class ParsedProfile(
    val profile: GameProfileEntity,
    val markers: List<MarkerEntity>,
)

/**
 * Formato estruturado e versionado (seção 14) para exportar/importar
 * perfis e para o backup completo. Usa `org.json`, já disponível no
 * Android, em vez de puxar uma biblioteca extra só para isso.
 */
object ProfileIO {

    private const val FORMAT_VERSION = 1

    fun exportProfile(profile: GameProfileEntity, markers: List<MarkerEntity>): String =
        profileToJson(profile, markers).toString(2)

    fun exportBackup(profiles: List<ParsedProfile>): String {
        val root = JSONObject()
        root.put("formatVersion", FORMAT_VERSION)
        root.put("type", "b13_backup")
        val array = JSONArray()
        profiles.forEach { array.put(profileToJson(it.profile, it.markers)) }
        root.put("profiles", array)
        return root.toString(2)
    }

    /** @throws IllegalArgumentException com mensagem legível se o arquivo for inválido. */
    fun parseProfile(json: String): ParsedProfile {
        val obj = JSONObject(json)
        validateVersion(obj)
        return parseProfileObject(obj)
    }

    fun parseBackup(json: String): List<ParsedProfile> {
        val root = JSONObject(json)
        validateVersion(root)
        if (root.optString("type") != "b13_backup") {
            throw IllegalArgumentException("Este arquivo não é um backup do B13 Mause Pro.")
        }
        val array = root.optJSONArray("profiles")
            ?: throw IllegalArgumentException("Backup corrompido: faltando a lista de perfis.")
        return (0 until array.length()).map { parseProfileObject(array.getJSONObject(it)) }
    }

    private fun validateVersion(obj: JSONObject) {
        val version = obj.optInt("formatVersion", -1)
        if (version != FORMAT_VERSION) {
            throw IllegalArgumentException(
                "Versão de arquivo não suportada (esperado $FORMAT_VERSION, encontrado $version)."
            )
        }
    }

    private fun profileToJson(profile: GameProfileEntity, markers: List<MarkerEntity>): JSONObject {
        val obj = JSONObject()
        obj.put("formatVersion", FORMAT_VERSION)
        obj.put("packageName", profile.packageName)
        obj.put("appName", profile.appName)
        val markersArray = JSONArray()
        markers.forEach { marker ->
            val markerObj = JSONObject()
            markerObj.put("controlType", marker.controlType)
            markerObj.put("normalizedX", marker.normalizedX)
            markerObj.put("normalizedY", marker.normalizedY)
            markerObj.put("sizeDp", marker.sizeDp)
            markerObj.put("opacity", marker.opacity)
            markerObj.put("label", marker.label)
            markerObj.put("androidKeyCode", marker.androidKeyCode ?: JSONObject.NULL)
            markerObj.put("sensitivity", marker.sensitivity)
            markersArray.put(markerObj)
        }
        obj.put("markers", markersArray)
        return obj
    }

    private fun parseProfileObject(obj: JSONObject): ParsedProfile {
        val packageName = obj.optString("packageName").ifBlank {
            throw IllegalArgumentException("Perfil sem packageName no arquivo.")
        }
        val appName = obj.optString("appName", packageName)
        val markersArray = obj.optJSONArray("markers") ?: JSONArray()

        val markers = (0 until markersArray.length()).map { i ->
            val m = markersArray.getJSONObject(i)
            MarkerEntity(
                gamePackageName = packageName,
                controlType = m.optString("controlType", "SIMPLE_BUTTON"),
                normalizedX = m.optDouble("normalizedX", 0.5).toFloat(),
                normalizedY = m.optDouble("normalizedY", 0.5).toFloat(),
                sizeDp = m.optDouble("sizeDp", 48.0).toFloat(),
                opacity = m.optDouble("opacity", 0.85).toFloat(),
                label = m.optString("label", ""),
                androidKeyCode = if (m.isNull("androidKeyCode")) null else m.optInt("androidKeyCode"),
                sensitivity = m.optDouble("sensitivity", 1.0).toFloat(),
            )
        }

        return ParsedProfile(
            profile = GameProfileEntity(
                packageName = packageName,
                appName = appName,
                addedAtEpochMillis = System.currentTimeMillis(),
            ),
            markers = markers,
        )
    }
}
