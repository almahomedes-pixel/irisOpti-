package io.sphynix.client.Launcher

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * Registro que escribe el motor nativo (iriOptic-log.txt). No se conoce su ruta exacta
 * (libSphynix.so la arma por partes), así que se prueban las ubicaciones probables y se usa la más reciente.
 */
object EngineLog {
    private const val NAME = "iriOptic-log.txt"

    private fun candidates(context: Context): List<File> {
        val ext = context.getExternalFilesDir(null)
        val shared = SharedGameStorage.storageRoot(context)
        return listOfNotNull(
            File(context.filesDir, "IriOptic/$NAME"),
            File(context.filesDir, NAME),
            ext?.let { File(it, "IriOptic/$NAME") },
            ext?.let { File(it, NAME) },
            File(shared, NAME),
            File(shared, "IriOptic/$NAME")
        )
    }

    fun find(context: Context): File? =
        candidates(context).filter { it.isFile && it.length() > 0 }.maxByOrNull { it.lastModified() }

    fun tail(context: Context, maxLines: Int = 120): String {
        val f = find(context) ?: return "El motor todavía no ha escrito registro (se crea al abrir Minecraft)."
        return try {
            f.readLines().takeLast(maxLines).joinToString("\n")
        } catch (e: Exception) {
            "No se pudo leer el registro: ${e.message}"
        }
    }

    fun share(context: Context) {
        val f = find(context) ?: return
        val copy = File(context.cacheDir, "engine-log.txt")
        f.copyTo(copy, overwrite = true)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", copy)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "IriOptic engine log")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Compartir registro").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
