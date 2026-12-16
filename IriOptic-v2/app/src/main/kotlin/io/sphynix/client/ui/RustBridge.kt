package io.sphynix.client.ui

/**
 * Stage 1 Rust bridge. Sphynix remains loaded by ShaderBridge as a safe fallback.
 * This bridge currently proves JNI connectivity and handles CPU-side work only.
 */
object RustBridge {
    private var loaded = false
    init { loaded = runCatching { System.loadLibrary("iri_core"); true }.getOrDefault(false) }

    external fun nativeVersion(): String
    external fun nativeInspectPack(path: String): String

    fun isAvailable(): Boolean = loaded
    fun versionSafe(): String = if (loaded) runCatching { nativeVersion() }.getOrDefault("Rust JNI unavailable") else "Rust core not packaged"
    fun inspectPackSafe(path: String): String = if (loaded) runCatching { nativeInspectPack(path) }.getOrDefault("Rust inspection failed") else "Rust core not packaged"
}
