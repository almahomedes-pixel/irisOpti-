package io.sphynix.client.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/** Zoom estilo OptiFine: la lógica real está en libSphynix.so (métodos JNI de instancia). */
object ZoomBridge {
    @Volatile
    var zooming = false
        private set

    var zoomingState by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    private val worker = Executors.newSingleThreadExecutor()

    private external fun nativeSetZoom(enable: Boolean): Boolean
    private external fun nativeAdjust(scaleFactor: Float)

    fun set(on: Boolean) {
        if (on == zooming) return
        zooming = on
        zoomingState = on
        worker.execute {
            val ok = runCatching { nativeSetZoom(on) }.getOrDefault(false)
            if (on && !ok) {
                zooming = false
                zoomingState = false
                failed = true
            }
        }
    }

    fun toggle() = set(!zooming)

    fun adjust(scaleFactor: Float) {
        if (!zooming || scaleFactor.isNaN() || scaleFactor.isInfinite() || scaleFactor <= 0f) return
        runCatching { nativeAdjust(scaleFactor) }
    }
}
