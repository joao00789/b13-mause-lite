package com.b13.mauselite

import android.content.Context
import java.io.File

/** Configurações locais do B13. Nada é lido do GG; apenas valores observáveis são reproduzidos. */
object Prefs {
    private const val NAME = "b13_settings"
    private const val TARGET = "target_package"
    private const val SIZE = "pointer_size_dp"
    private const val HOT_X = "hotspot_x"
    private const val HOT_Y = "hotspot_y"
    private const val SENS_X = "sens_x"
    private const val SENS_Y = "sens_y"
    private const val ACCEL = "accel"
    private const val RESET_EDGE = "reset_edge"
    private const val CURVE = "curve"

    const val POINTER_NAME = "pointer.png"

    data class Config(
        val targetPackage: String = "",
        val pointerSizeDp: Float = 20f,
        val hotspotX: Float = 0.08f,
        val hotspotY: Float = 0.06f,
        val sensitivityX: Float = 320f,
        val sensitivityY: Float = 320f,
        val acceleration: Float = 1f,
        val resetAtEdge: Boolean = true,
        val curve: Boolean = true
    ) {
        fun toJson(): String = org.json.JSONObject()
            .put("sizeDp", pointerSizeDp.toDouble())
            .put("hotX", hotspotX.toDouble())
            .put("hotY", hotspotY.toDouble())
            .put("sensX", sensitivityX.toDouble())
            .put("sensY", sensitivityY.toDouble())
            .put("accel", acceleration.toDouble())
            .put("resetAtEdge", resetAtEdge)
            .put("curve", curve)
            .toString()
    }

    fun pointerFile(context: Context): File = File(context.filesDir, POINTER_NAME)

    fun load(context: Context): Config {
        val p = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        return Config(
            targetPackage = p.getString(TARGET, "").orEmpty(),
            pointerSizeDp = p.getFloat(SIZE, 20f).coerceIn(12f, 48f),
            hotspotX = p.getFloat(HOT_X, 0.08f).coerceIn(0f, 1f),
            hotspotY = p.getFloat(HOT_Y, 0.06f).coerceIn(0f, 1f),
            sensitivityX = p.getFloat(SENS_X, 320f).coerceIn(0f, 500f),
            sensitivityY = p.getFloat(SENS_Y, 320f).coerceIn(0f, 500f),
            acceleration = p.getFloat(ACCEL, 1f).coerceIn(0f, 1f),
            resetAtEdge = p.getBoolean(RESET_EDGE, true),
            curve = p.getBoolean(CURVE, true)
        )
    }

    fun save(context: Context, config: Config) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString(TARGET, config.targetPackage)
            .putFloat(SIZE, config.pointerSizeDp)
            .putFloat(HOT_X, config.hotspotX)
            .putFloat(HOT_Y, config.hotspotY)
            .putFloat(SENS_X, config.sensitivityX)
            .putFloat(SENS_Y, config.sensitivityY)
            .putFloat(ACCEL, config.acceleration)
            .putBoolean(RESET_EDGE, config.resetAtEdge)
            .putBoolean(CURVE, config.curve)
            .apply()
    }
}
