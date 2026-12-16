package io.sphynix.client.ui

/**
 * Órdenes hacia el motor de shaders. Los nombres salen del vocabulario que contiene libSphynix.so
 * ("toggle", "pack-select", "rescan", "reset_options", "profile"...), pero el original (ModMenu) se perdió y
 * el formato exacto de los valores NO está verificado. El menú comprueba el estado después de cada orden
 * y avisa si el motor no cambió nada.
 */
object ShaderActions {
    fun toggle(name: String) = ShaderBridge.action("toggle", name)
    fun selectPack(id: String) = ShaderBridge.action("pack-select", id)
    /** "Reload Pack" del gestor nativo: recompila el shader actual. */
    fun reload() = ShaderBridge.action("reload", "")
    fun rescan() = ShaderBridge.action("rescan", "")
    fun resetOptions() = ShaderBridge.action("reset_options", "")
    fun applyProfile(id: String) = ShaderBridge.action("profile", id)
    fun setValue(key: String, value: String) = ShaderBridge.action(key, value)
}
