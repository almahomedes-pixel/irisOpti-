package io.sphynix.client.ui

import android.content.Context

internal object MenuPrefs {
    private const val FILE = "irioptic_menu"
    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun showFps(c: Context) = p(c).getBoolean("fps", true)
    fun setShowFps(c: Context, v: Boolean) = p(c).edit().putBoolean("fps", v).apply()

    /** HUD con CPU / GPU / temperatura junto a los FPS. */
    fun showHud(c: Context) = p(c).getBoolean("hud", true)
    fun setShowHud(c: Context, v: Boolean) = p(c).edit().putBoolean("hud", v).apply()

    fun vsyncOff(c: Context) = p(c).getBoolean("vsyncOff", false)
    fun setVsyncOff(c: Context, v: Boolean) = p(c).edit().putBoolean("vsyncOff", v).apply()

    fun zoomButton(c: Context) = p(c).getBoolean("zoomButton", true)
    fun setZoomButton(c: Context, v: Boolean) = p(c).edit().putBoolean("zoomButton", v).apply()
}
