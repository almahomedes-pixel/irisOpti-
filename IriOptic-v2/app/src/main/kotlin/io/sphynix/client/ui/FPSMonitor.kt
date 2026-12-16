package io.sphynix.client.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

object FPSMonitor {
    private var current by mutableIntStateOf(0)

    /** Llamado desde código nativo / desde el overlay. */
    @JvmStatic
    fun updateFPS(fps: Int) {
        current = fps
    }

    val fps: Int get() = current
}
