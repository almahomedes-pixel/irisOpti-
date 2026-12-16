package io.sphynix.client.ui

import android.content.Context
import android.util.Log
import io.sphynix.client.Launcher.SharedGameStorage
import java.io.File

/**
 * Ajustes del juego que se guardan "pendientes" y se escriben en options.txt justo antes de
 * arrancar Minecraft (el juego pisa options.txt al cerrarse, por eso no se editan en caliente).
 */
object PerformanceSettings {
    private const val TAG = "PerformanceSettings"
    private const val FILE = "irioptic_pending_options"

    /** Claves reales de options.txt de Bedrock que expone el menú. */
    const val KEY_VIEW_DISTANCE = "gfx_viewdistance"
    const val KEY_MAX_FPS = "gfx_max_framerate"

    /** Modo gráfico: 1 = Fancy (los shaders no funcionan con Vibrant Visuals). Mejor esfuerzo: si el juego no
     *  conoce la clave en tu versión, la ignora; el ajuste manual está en Ajustes > Vídeo. */
    const val KEY_GRAPHICS_MODE = "graphics_mode"
    const val KEY_FANCY = "gfx_fancygraphics"

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun pending(context: Context): Map<String, String> =
        prefs(context).all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

    fun setPending(context: Context, key: String, value: String) {
        prefs(context).edit().putString(key, value).apply()
    }

    fun clearPending(context: Context, key: String) {
        prefs(context).edit().remove(key).apply()
    }

    fun applyPendingGameOptions(context: Context) {
        val pending = pending(context)
        if (pending.isEmpty()) return
        try {
            val dir = SharedGameStorage.minecraftDirectory(context).apply { mkdirs() }
            val file = File(dir, "options.txt")
            val lines = if (file.exists()) file.readLines().toMutableList() else mutableListOf()
            val left = pending.toMutableMap()
            for (i in lines.indices) {
                val key = lines[i].substringBefore(':', "")
                left.remove(key)?.let { lines[i] = "$key:$it" }
            }
            left.forEach { (k, v) -> lines += "$k:$v" }
            file.writeText(lines.joinToString("\n") + "\n")
            prefs(context).edit().clear().apply()
            Log.i(TAG, "Applied ${pending.size} pending game option(s)")
        } catch (e: Exception) {
            Log.w(TAG, "Could not apply pending options: ${e.message}")
        }
    }
}
