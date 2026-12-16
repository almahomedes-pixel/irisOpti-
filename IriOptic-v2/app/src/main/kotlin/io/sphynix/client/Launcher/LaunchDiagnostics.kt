package io.sphynix.client.Launcher

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diario de arranque. Si Minecraft se cierra antes de terminar de cargar (crash nativo),
 * en el siguiente inicio se genera un informe con el último paso completado.
 */
object LaunchDiagnostics {
    data class Entry(val time: String, val message: String, val error: Boolean)
    data class CrashReport(val file: File, val reason: String)

    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val fileFmt = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
    private val lock = Any()
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries

    private fun activeLog(c: Context) = File(c.filesDir, "launch/active-launch.log")
    private fun prefs(c: Context) = c.getSharedPreferences("launch_diagnostics", Context.MODE_PRIVATE)

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { if (!e.javaClass.name.endsWith("SuperNotCalledException")) saveFailure(app, "Uncaught exception on ${t.name}", e) } catch (_: Throwable) {}
            previous?.uncaughtException(t, e)
        }
    }

    /** Si quedó un diario activo de un arranque anterior, ese arranque nunca terminó. */
    fun recoverInterruptedLaunch(context: Context): CrashReport? {
        if (!activeLog(context).exists()) return null
        return saveFailure(
            context,
            "Minecraft closed before launch completed. This is commonly a native crash; " +
                "the launch journal below records the last completed stage.",
            null
        )
    }

    fun begin(context: Context) {
        synchronized(lock) {
            val f = activeLog(context)
            f.parentFile?.mkdirs()
            f.writeText(
                "IriOptic launch journal\nStarted: ${Date()}\n" +
                    "Device: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                    "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n\n"
            )
            _entries.value = emptyList()
        }
    }

    fun record(context: Context, message: String, error: Boolean = false) {
        synchronized(lock) {
            val time = timeFmt.format(Date())
            _entries.value = _entries.value + Entry(time, message, error)
            val f = activeLog(context)
            f.parentFile?.mkdirs()
            f.appendText("[$time] ${if (error) "ERROR " else ""}$message\n")
        }
    }

    fun markReady(context: Context) {
        synchronized(lock) {
            record(context, "Minecraft launch completed")
            activeLog(context).delete()
        }
    }

    fun cancel(context: Context, reason: String) {
        synchronized(lock) {
            record(context, reason)
            activeLog(context).delete()
        }
    }

    fun saveFailure(context: Context, reason: String, error: Throwable?): CrashReport {
        synchronized(lock) {
            val dir = reportDirectory(context).apply { mkdirs() }
            val file = File(dir, "irioptic-launch-crash-${fileFmt.format(Date())}.txt")
            val journal = activeLog(context).takeIf { it.exists() }?.readText() ?: "(no journal)"
            file.writeText(buildString {
                append("IriOptic launch failure\n")
                append("Reason: ").append(reason).append("\n\n")
                append("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n\n")
                append("--- Launch journal ---\n").append(journal).append('\n')
                if (error != null) append("--- Stack trace ---\n").append(stackTrace(error)).append('\n')
            })
            activeLog(context).delete()
            prefs(context).edit()
                .putString("pending_path", file.absolutePath)
                .putString("pending_reason", reason)
                .commit()
            return CrashReport(file, reason)
        }
    }

    fun consumePendingReport(context: Context): CrashReport? {
        val p = prefs(context)
        val path = p.getString("pending_path", null) ?: return null
        val reason = p.getString("pending_reason", "") ?: ""
        p.edit().remove("pending_path").remove("pending_reason").apply()
        val f = File(path)
        return if (f.exists()) CrashReport(f, reason) else null
    }

    fun share(context: Context, report: CrashReport) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", report.file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "IriOptic crash report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Compartir informe").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun reportDirectory(context: Context): File =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir, "IriOptic/Crash Reports")

    private fun stackTrace(t: Throwable): String = StringWriter().also { t.printStackTrace(PrintWriter(it)) }.toString()
}
