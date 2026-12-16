package io.sphynix.client.Launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import java.io.File

/** Carpeta compartida /sdcard/games/IriOptic/games/com.mojang (mundos, packs, options.txt). */
object SharedGameStorage {
    private const val TAG = "SharedGameStorage"
    private const val CLIENT_DIRECTORY = "games/IriOptic"
    private const val GAME_DIRECTORY = "games/com.mojang"
    const val STORAGE_PERMISSION_REQUEST = 407

    fun hasAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else context.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == 0

    fun requestAccess(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 30) {
            val specific = Intent(
                "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                Uri.parse("package:" + activity.packageName)
            )
            try { activity.startActivity(specific); return } catch (_: Throwable) {}
            activity.startActivity(Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"))
            return
        }
        activity.requestPermissions(arrayOf("android.permission.WRITE_EXTERNAL_STORAGE"), STORAGE_PERMISSION_REQUEST)
    }

    fun storageRoot(context: Context): File =
        if (hasAccess(context)) File(Environment.getExternalStorageDirectory(), CLIENT_DIRECTORY)
        else context.getExternalFilesDir(null) ?: context.filesDir

    fun minecraftDirectory(context: Context): File =
        File(storageRoot(context), "$GAME_DIRECTORY/minecraftpe")

    /** Copia (sin pisar) datos antiguos del almacenamiento privado / carpetas previas a la compartida. */
    fun migratePrivateGameData(context: Context): Int {
        if (!hasAccess(context)) return 0
        val ext = Environment.getExternalStorageDirectory()
        val target = File(storageRoot(context), GAME_DIRECTORY)
        if (!target.exists() && !target.mkdirs()) {
            Log.w(TAG, "Could not create ${target.absolutePath}")
            return 0
        }
        val sources = listOfNotNull(
            context.getExternalFilesDir(null)?.let { File(it, GAME_DIRECTORY) },
            File(ext, GAME_DIRECTORY).takeIf { it.isDirectory },
            File(ext, "SphynixClient/games/com.mojang").takeIf { it.isDirectory }
        ).filter { it.isDirectory && it.absolutePath != target.absolutePath }

        var copied = 0
        for (src in sources) {
            for (f in src.walkTopDown()) {
                val dst = File(target, f.relativeTo(src).path)
                try {
                    if (f.isDirectory) {
                        if (!dst.exists()) dst.mkdirs()
                    } else if (!dst.exists()) {
                        dst.parentFile?.mkdirs()
                        f.inputStream().use { i -> dst.outputStream().use { o -> i.copyTo(o) } }
                        copied++
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not move ${f.name}: ${e.message}")
                }
            }
        }
        if (copied > 0) Log.i(TAG, "Migrated $copied Minecraft files to shared storage")
        return copied
    }
}
