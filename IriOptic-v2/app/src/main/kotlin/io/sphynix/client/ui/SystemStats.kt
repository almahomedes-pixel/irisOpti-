package io.sphynix.client.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Mide FPS, CPU, GPU, temperatura y RAM cada 500 ms.
 *  - FPS: los da el motor nativo (ShaderBridge.fps()).
 *  - CPU: tiempo de CPU del propio proceso / capacidad total (Android 8+ no deja leer /proc/stat).
 *  - GPU: carga y frecuencia leídas de sysfs (Adreno/Mali). Android 10 suele bloquearlo por SELinux:
 *    si no se puede leer, el valor es null y la interfaz muestra "N/D".
 */
object SystemStats {
    data class Snapshot(
        val fps: Int = 0,
        val fpsHistory: List<Int> = emptyList(),
        val cpuPercent: Int = 0,
        val cpuMhz: Int? = null,
        val gpuPercent: Int? = null,
        val gpuMhz: Int? = null,
        val tempC: Float? = null,
        val thermal: String = "",
        val ramUsedMb: Int = 0,
        val ramTotalMb: Int = 0
    ) {
        val frameMs: Float get() = if (fps > 0) 1000f / fps else 0f
    }

    var snapshot by mutableStateOf(Snapshot())
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var users = 0
    private val history = ArrayDeque<Int>()
    private var lastCpuMs = 0L
    private var lastWallMs = 0L

    private val gpuLoadPaths = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/class/kgsl/kgsl-3d0/devfreq/gpu_load",
        "/sys/kernel/gpu/gpu_busy",
        "/sys/class/misc/mali0/device/utilization",
        "/sys/devices/platform/mali/utilization"
    )
    private val gpuFreqPaths = listOf(
        "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
        "/sys/class/kgsl/kgsl-3d0/gpuclk",
        "/sys/class/misc/mali0/device/clock",
        "/sys/kernel/gpu/gpu_clock"
    )

    @Synchronized
    fun start(context: Context) {
        users++
        if (job?.isActive == true) return
        val app = context.applicationContext
        lastCpuMs = 0L
        job = scope.launch {
            while (isActive) {
                snapshot = sample(app)
                delay(500)
            }
        }
    }

    @Synchronized
    fun stop() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) {
            job?.cancel()
            job = null
        }
    }

    private fun sample(context: Context): Snapshot {
        val fps = ShaderBridge.fps()
        FPSMonitor.updateFPS(fps)
        history.addLast(fps)
        while (history.size > 60) history.removeFirst()

        // CPU del proceso
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val cpuMs = Process.getElapsedCpuTime()
        val wall = SystemClock.elapsedRealtime()
        val cpu = if (lastWallMs != 0L && wall > lastWallMs && lastCpuMs != 0L)
            (((cpuMs - lastCpuMs).toFloat() / (wall - lastWallMs)) / cores * 100f).toInt().coerceIn(0, 100)
        else snapshot.cpuPercent
        lastCpuMs = cpuMs
        lastWallMs = wall

        // Frecuencia media de CPU
        val freqs = (0 until cores).mapNotNull { readInt("/sys/devices/system/cpu/cpu$it/cpufreq/scaling_cur_freq") }
        val cpuMhz = if (freqs.isEmpty()) null else freqs.average().toInt() / 1000

        // GPU
        val gpu = gpuLoadPaths.firstNotNullOfOrNull { readInt(it) }?.coerceIn(0, 100)
        val gpuRaw = gpuFreqPaths.firstNotNullOfOrNull { readInt(it) }
        val gpuMhz = gpuRaw?.let { if (it > 1_000_000) it / 1_000_000 else if (it > 10_000) it / 1000 else it }

        // Temperatura (batería) y estado térmico
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE }?.let { it / 10f }
        val thermal = if (Build.VERSION.SDK_INT >= 29) {
            when ((context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Templado"
                PowerManager.THERMAL_STATUS_MODERATE -> "Caliente"
                PowerManager.THERMAL_STATUS_SEVERE -> "Muy caliente"
                PowerManager.THERMAL_STATUS_CRITICAL, PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Crítico"
                else -> ""
            }
        } else ""

        // RAM
        val mi = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(mi)
        val total = (mi.totalMem / 1048576L).toInt()
        val used = total - (mi.availMem / 1048576L).toInt()

        return Snapshot(fps, history.toList(), cpu, cpuMhz, gpu, gpuMhz, temp, thermal, used, total)
    }

    private fun readInt(path: String): Int? = try {
        val text = File(path).readText().trim()
        Regex("\\d+").find(text)?.value?.toLongOrNull()?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
    } catch (_: Throwable) { null }
}

/** Arranca el muestreo mientras el composable esté en pantalla. */
@Composable
fun rememberSystemStats(): SystemStats.Snapshot {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        SystemStats.start(ctx)
        onDispose { SystemStats.stop() }
    }
    return SystemStats.snapshot
}
