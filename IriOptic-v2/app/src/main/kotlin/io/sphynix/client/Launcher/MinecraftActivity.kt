package io.sphynix.client.Launcher

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.AssetManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.mojang.minecraftpe.MainActivity
import io.sphynix.client.ComposeOverlay
import io.sphynix.client.ExternalInputMonitor
import io.sphynix.client.ui.PerformanceSettings
import io.sphynix.client.ui.ZoomBridge
import org.conscrypt.Conscrypt
import java.security.Security

/**
 * Actividad del juego: hereda la MainActivity de Mojang (clases extraídas de tu APK) y
 * añade zoom, ratón/OTG, almacenamiento compartido y el arranque del núcleo nativo Sphynix.
 */
class MinecraftActivity : MainActivity() {

    private var gameManager: GamePackageManager? = null
    private var launchReady = false
    private var exitDialogShowing = false
    private var zoomFromKey = false
    private val launchHandler = Handler(Looper.getMainLooper())

    // libSphynix.so exporta estos símbolos con este nombre de clase: no renombrar.
    private external fun nativeOnLauncherLoaded(libPath: String)
    private external fun nativeOnGameSurfaceCreated(surface: android.view.Surface)

    private val zoomPinchDetector: ScaleGestureDetector by lazy {
        ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean = ZoomBridge.zooming
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!ZoomBridge.zooming) return false
                val f = detector.scaleFactor
                if (f.isNaN() || f.isInfinite() || f <= 0f || Math.abs(f - 1f) <= 0.002f) return true
                ZoomBridge.adjust(f)
                return true
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val app = applicationContext
        try {
            LaunchDiagnostics.install(app)
            LaunchDiagnostics.record(app, "Minecraft activity created")
            PerformanceSettings.applyPendingGameOptions(app)

            LaunchDiagnostics.record(app, "Initializing game package manager")
            val manager = GamePackageManager.getInstance(app)
            gameManager = manager

            LaunchDiagnostics.record(app, "Setting up security provider")
            try {
                Security.insertProviderAt(Conscrypt.newProvider(), 1)
            } catch (e: Exception) {
                Log.w(TAG, "Conscrypt init failed: ${e.message}")
            }

            LaunchDiagnostics.record(app, "Loading Minecraft native libraries")
            if (manager.hasLoadedAllRequiredLibraries()) {
                LaunchDiagnostics.record(app, "Minecraft native libraries already preloaded")
            } else {
                manager.loadAllLibraries { r ->
                    LaunchDiagnostics.record(
                        app,
                        (if (r.loaded) "Loaded" else "FAILED to load") + " ${r.name} (${r.failure ?: r.source})",
                        !r.loaded
                    )
                }
            }

            if (!intent.getBooleanExtra("MODS_ENABLED", false)) {
                LaunchDiagnostics.record(app, "Loading Sphynix native core")
                System.loadLibrary("Sphynix")
                LaunchDiagnostics.record(app, "Loaded libSphynix.so (system loader)")

                val info = manager.packageContext.applicationInfo
                val splits = info.splitPublicSourceDirs
                val libPath = if (splits != null && splits.isNotEmpty())
                    app.cacheDir.path + "/lib/" + Build.CPU_ABI + "/libminecraftpe.so"
                else
                    info.nativeLibraryDir + "/libminecraftpe.so"
                nativeOnLauncherLoaded(libPath)
            }

            Log.i(TAG, "Game initialized successfully, calling super.onCreate()")
            LaunchDiagnostics.record(app, "Starting Minecraft")
            ComposeOverlay.attach(this)
            super.onCreate(savedInstanceState)
            installVulkanBootSurfaceObserver()
            ExternalInputMonitor.start(app)
            announceImport(intent)

            // A los 8 s sin crash damos el arranque por bueno y abrimos la capa del menú
            launchHandler.postDelayed({
                launchReady = true
                LaunchDiagnostics.markReady(applicationContext)
                ComposeOverlay.inject()
            }, 8000L)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize game", t)
            LaunchDiagnostics.saveFailure(app, "Minecraft initialization failed", t)
            Toast.makeText(this, "Failed to load game: ${t.message}", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        announceImport(intent)
    }

    private fun announceImport(intent: Intent?) {
        val data: Uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        ComposeOverlay.showImport(data.lastPathSegment ?: "paquete")
    }

    override fun onDestroy() {
        launchHandler.removeCallbacksAndMessages(null)
        ExternalInputMonitor.stop(applicationContext)
        if (isFinishing && !launchReady) {
            LaunchDiagnostics.cancel(applicationContext, "Minecraft closed before launch completed")
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        ComposeOverlay.attach(this)
        ExternalInputMonitor.start(applicationContext)
    }

    // ---------------------------------------------------------------- entrada

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (ZoomBridge.zooming && event.actionMasked == MotionEvent.ACTION_SCROLL) {
            val v = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (v != 0f) {
                ZoomBridge.adjust(if (v > 0f) 1.15f else 0.86956525f)
                return true
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onPointerCaptureChanged(hasCapture: Boolean) {
        super.onPointerCaptureChanged(hasCapture)
        Log.i(TAG, "OTG pointer capture changed: $hasCapture")
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Botón "atrás" del ratón = clic secundario dentro del juego
        if (event.keyCode == KeyEvent.KEYCODE_BACK && isMouseKeyEvent(event)) {
            gameInputSurface()?.let { dispatchSecondaryMouseButton(it, event); return true }
        }
        // Tecla C = zoom mantenido (solo con el puntero capturado)
        if (event.keyCode == KeyEvent.KEYCODE_C) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
                window.decorView.hasPointerCapture() && !ZoomBridge.zooming
            ) {
                ZoomBridge.set(true)
                zoomFromKey = true
            } else if (event.action == KeyEvent.ACTION_UP && zoomFromKey) {
                ZoomBridge.set(false)
                zoomFromKey = false
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onTrackballEvent(event: MotionEvent): Boolean = dispatchGenericMotionEvent(event)

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (ZoomBridge.zooming && isTouchscreenEvent(event)) zoomPinchDetector.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }

    private fun isMouseInput(deviceId: Int): Boolean {
        val s = InputDevice.getDevice(deviceId)?.sources ?: return false
        return (s and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
            (s and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD
    }

    private fun isTouchscreenEvent(e: MotionEvent) =
        (e.source and InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN

    private fun isMouseKeyEvent(e: KeyEvent) =
        (e.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE || isMouseInput(e.deviceId)

    private fun dispatchSecondaryMouseButton(surface: View, key: KeyEvent) {
        val down = key.action == KeyEvent.ACTION_DOWN
        val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { x = 0f; y = 0f; pressure = if (down) 1f else 0f; size = 1f })
        val ev = MotionEvent.obtain(
            key.downTime, key.eventTime,
            if (down) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_UP,
            1, props, coords, key.metaState,
            if (down) MotionEvent.BUTTON_SECONDARY else 0,
            1f, 1f, key.deviceId, 0, InputDevice.SOURCE_MOUSE, 0
        )
        surface.dispatchGenericMotionEvent(ev)
        ev.recycle()
    }

    // --------------------------------------------------------------- superficie

    private fun gameInputSurface(): View? = findGameSurface(window.decorView)

    private fun findGameSurface(v: View): View? {
        if (v is SurfaceView || v is TextureView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findGameSurface(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun installVulkanBootSurfaceObserver() {
        val sv = gameInputSurface() as? SurfaceView ?: run {
            Log.w(TAG, "No Minecraft SurfaceView found for Vulkan boot probe"); return
        }
        sv.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) {
                if (h.surface?.isValid == true) nativeOnGameSurfaceCreated(h.surface)
            }
            override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {}
            override fun surfaceDestroyed(h: SurfaceHolder) {}
        })
        if (sv.holder.surface?.isValid == true) nativeOnGameSurfaceCreated(sv.holder.surface)
    }

    // -------------------------------------------------------------------- varios

    @Deprecated("Deprecated in Android API 33; used because this activity hosts a native game view.")
    override fun onBackPressed() {
        if (exitDialogShowing || isFinishing) return
        exitDialogShowing = true
        AlertDialog.Builder(this)
            .setTitle("Return to launcher?")
            .setMessage("Minecraft will be closed and you will return to the IriOptic launcher.")
            .setNegativeButton("Stay in Minecraft") { d, _ -> exitDialogShowing = false; d.dismiss() }
            .setOnCancelListener { exitDialogShowing = false }
            .setPositiveButton("Return to launcher") { d, _ ->
                exitDialogShowing = false
                LaunchDiagnostics.cancel(applicationContext, "Player returned to launcher")
                d.dismiss()
                finish()
            }
            .show()
    }

    override fun getAssets(): AssetManager = gameManager?.assetManager ?: super.getAssets()

    override fun getExternalStoragePath(): String = SharedGameStorage.storageRoot(this).absolutePath

    override fun checkPermission(permission: String, pid: Int, uid: Int): Int {
        if ((permission == "android.permission.WRITE_EXTERNAL_STORAGE" ||
                permission == "android.permission.READ_EXTERNAL_STORAGE") && SharedGameStorage.hasAccess(this)
        ) return android.content.pm.PackageManager.PERMISSION_GRANTED
        return super.checkPermission(permission, pid, uid)
    }

    override fun requestStoragePermission(i: Int) {
        if (SharedGameStorage.hasAccess(this)) {
            mLastPermissionRequestReason = i
            onRequestPermissionsResult(
                1, arrayOf("android.permission.WRITE_EXTERNAL_STORAGE"),
                intArrayOf(android.content.pm.PackageManager.PERMISSION_GRANTED)
            )
            return
        }
        runCatching { SharedGameStorage.requestAccess(this) }
        super.requestStoragePermission(i)
    }

    companion object {
        private const val TAG = "MinecraftActivity"
    }
}
