package io.sphynix.client.Launcher

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.os.Build
import android.util.Log
import java.io.File
import java.util.zip.ZipFile

/**
 * Localiza el Minecraft Bedrock instalado en el teléfono (release / beta / preview),
 * extrae sus librerías nativas y construye un AssetManager con sus assets.
 * No se incluye ningún archivo del juego: todo sale de TU instalación.
 */
class GamePackageManager private constructor(private val context: Context) {

    data class LibraryLoadResult(
        val name: String,
        val loaded: Boolean,
        val source: String,
        val failure: String? = null
    )

    private val knownPackages = KNOWN_PACKAGES
    private val requiredLibs = arrayOf(
        "libc++_shared.so", "libfmod.so", "libMediaDecoders_Android.so",
        "libmaesdk.so", "libHttpClient.Android.so", "libminecraftpe.so"
    )
    // Estas viajan dentro de este APK y se cargan con el cargador del sistema
    private val systemLoadLibs = arrayOf("libpairipcore.so", "libPlayFabMultiplayer.so", "libmaesdk.so")
    private val loadedLibraries = LinkedHashMap<String, LibraryLoadResult>()

    val packageContext: Context
    private val nativeLibDir: String
    val assetManager: AssetManager

    init {
        val pkg = knownPackages.firstOrNull { isPackageInstalled(it) }
            ?: throw IllegalStateException("Minecraft not found")
        packageContext = context.createPackageContext(pkg, Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY)
        nativeLibDir = resolveNativeLibDir()
        extractLibraries()
        assetManager = createAssetManager()
    }

    val requiredLibraryNames: List<String> get() = requiredLibs.asList()

    val versionName: String?
        get() = try {
            context.packageManager.getPackageInfo(packageContext.packageName, 0).versionName
        } catch (_: Exception) { null }

    private fun isPackageInstalled(name: String): Boolean = try {
        context.packageManager.getPackageInfo(name, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    private fun resolveNativeLibDir(): String {
        val info = packageContext.applicationInfo
        val splits = info.splitPublicSourceDirs
        if (splits != null && splits.isNotEmpty()) {
            val dir = File(context.cacheDir, "lib/" + deviceAbi())
            dir.mkdirs()
            return dir.absolutePath
        }
        return info.nativeLibraryDir
    }

    @Suppress("DEPRECATION")
    private fun deviceAbi(): String {
        Build.SUPPORTED_64_BIT_ABIS.firstOrNull { it.contains("arm64-v8a") || it.contains("x86_64") }?.let { return it }
        Build.SUPPORTED_32_BIT_ABIS.firstOrNull { it.contains("armeabi-v7a") || it.contains("x86") }?.let { return it }
        return Build.CPU_ABI
    }

    private fun extractLibraries() {
        val info = packageContext.applicationInfo
        val out = File(nativeLibDir)
        if (File(info.nativeLibraryDir).exists()) copyFromNativeDir(info.nativeLibraryDir, out)

        val apks = ArrayList<String>()
        info.sourceDir?.let { apks += it }
        info.splitPublicSourceDirs?.let { apks += it }
        apks.forEach { extractFromApk(it, out) }
        verifyLibraries(out)
    }

    private fun copyFromNativeDir(sourceDir: String, destDir: File) {
        val src = File(sourceDir)
        if (!src.exists()) return
        for (name in requiredLibs) {
            val from = File(src, name)
            val to = File(destDir, name)
            if (from.exists() && from.length() > 0) {
                try {
                    from.copyTo(to, overwrite = true)
                    to.setReadable(true); to.setExecutable(true)
                    Log.d(TAG, "Copied $name")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to copy $name: ${e.message}")
                }
            }
        }
    }

    private fun extractFromApk(apkPath: String, outDir: File) {
        try {
            ZipFile(apkPath).use { zip ->
                val prefix = "lib/" + deviceAbi()
                for (name in requiredLibs) {
                    val entry = zip.getEntry("$prefix/$name") ?: continue
                    val file = File(outDir, name)
                    if (file.exists() && file.length() > 0) continue
                    zip.getInputStream(entry).use { i -> file.outputStream().use { o -> i.copyTo(o) } }
                    file.setReadable(true); file.setExecutable(true)
                    Log.d(TAG, "Extracted $name from ${File(apkPath).name}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to extract from $apkPath: ${e.message}")
        }
    }

    private fun verifyLibraries(dir: File) {
        val missing = requiredLibs.filter { !File(dir, it).let { f -> f.exists() && f.length() > 0 } }
        if (missing.isEmpty()) Log.i(TAG, "All libraries verified")
        else Log.w(TAG, "Missing libraries: " + missing.joinToString(", "))
    }

    private fun createAssetManager(): AssetManager {
        val am = AssetManager::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        val add = AssetManager::class.java.getMethod("addAssetPath", String::class.java)
        val base = packageContext.packageResourcePath
        add.invoke(am, base)
        val pack = base.replace("base.apk", "split_install_pack.apk")
        if (File(pack).exists()) add.invoke(am, pack)
        add.invoke(am, context.packageResourcePath)
        return am
    }

    @Synchronized
    fun loadLibrary(name: String): LibraryLoadResult {
        loadedLibraries[name]?.let { return it.copy(source = "already loaded (${it.source})", failure = null) }

        val fileName = if (name.startsWith("lib")) name else "lib$name.so"
        val file = File(nativeLibDir, fileName)
        val bare = name.removePrefix("lib").removeSuffix(".so")

        val result = try {
            when {
                fileName in systemLoadLibs -> {
                    System.loadLibrary(bare)
                    LibraryLoadResult(name, true, "system loader")
                }
                file.exists() -> {
                    System.load(file.absolutePath)
                    LibraryLoadResult(name, true, file.absolutePath)
                }
                else -> {
                    System.loadLibrary(bare)
                    LibraryLoadResult(name, true, "system loader (fallback)")
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to load $name: ${t.message}")
            LibraryLoadResult(name, false, "not loaded", t.message ?: t.javaClass.simpleName)
        }
        if (result.loaded) loadedLibraries[name] = result
        return result
    }

    fun loadAllLibraries(onResult: (LibraryLoadResult) -> Unit = {}) {
        for (name in requiredLibs) onResult(loadLibrary(name))
    }

    @Synchronized
    fun hasLoadedAllRequiredLibraries(): Boolean =
        requiredLibs.all { loadedLibraries[it]?.loaded == true }

    companion object {
        private const val TAG = "GamePackageManager"
        private val KNOWN_PACKAGES = arrayOf(
            "com.mojang.minecraftpe", "com.mojang.minecraftpe.beta", "com.mojang.minecraftpe.preview"
        )

        /** Versiones que el motor nativo menciona en su código (libSphynix.so). */
        val ENGINE_MENTIONED_VERSIONS = listOf("1.26.52", "1.26.62")

        /** Detección ligera (sin extraer nada): paquete y versión de Minecraft instalados, o null. */
        fun detectInstalled(context: Context): Pair<String, String?>? {
            for (pkg in KNOWN_PACKAGES) {
                try {
                    return pkg to context.packageManager.getPackageInfo(pkg, 0).versionName
                } catch (_: PackageManager.NameNotFoundException) {
                }
            }
            return null
        }

        @Volatile
        private var instance: GamePackageManager? = null

        fun getInstance(context: Context): GamePackageManager =
            instance ?: synchronized(this) {
                instance ?: GamePackageManager(context.applicationContext).also { instance = it }
            }

        fun isInitialized(): Boolean = instance != null
    }
}
