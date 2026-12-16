package io.sphynix.client.ui

/** Puente hacia el motor de shaders nativo (libSphynix.so). Todos los métodos son a prueba de fallos. */
object ShaderBridge {
    init {
        runCatching { System.loadLibrary("Sphynix") }
    }

    private external fun nativeAction(key: String, value: String)
    private external fun nativeFps(): Int
    private external fun nativeGamePaused(): Boolean
    private external fun nativeOpenManager()
    private external fun nativeSetVsyncOff(off: Boolean)
    private external fun nativeState(): String

    fun fps(): Int = runCatching { nativeFps() }.getOrDefault(0)

    fun openManager(): Boolean = runCatching { nativeOpenManager() }.isSuccess

    fun state(): ShaderState = runCatching { ShaderState.parse(nativeState()) }.getOrDefault(ShaderState())

    fun action(key: String, value: String) {
        runCatching { nativeAction(key, value) }
    }

    fun gamePaused(): Boolean = runCatching { nativeGamePaused() }.getOrDefault(false)

    fun setVsyncOff(off: Boolean) {
        runCatching { nativeSetVsyncOff(off) }
    }
}
