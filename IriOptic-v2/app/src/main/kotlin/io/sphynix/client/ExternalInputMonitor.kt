package io.sphynix.client

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import io.sphynix.client.Launcher.LaunchDiagnostics

/** Vigila teclado / ratón / mando OTG y lo apunta en el diario de arranque. */
object ExternalInputMonitor : InputManager.InputDeviceListener {
    private var appContext: Context? = null
    private var manager: InputManager? = null
    private var listening = false

    @Volatile
    var hasExternalMouse = false
        private set

    fun start(context: Context) {
        if (listening) return
        appContext = context.applicationContext
        manager = context.getSystemService(InputManager::class.java)
        manager?.registerInputDeviceListener(this, null)
        listening = true
        reportConnectedDevices()
    }

    fun stop(@Suppress("UNUSED_PARAMETER") context: Context) {
        manager?.unregisterInputDeviceListener(this)
        manager = null
        appContext = null
        listening = false
        hasExternalMouse = false
    }

    override fun onInputDeviceAdded(deviceId: Int) = reportDevice(deviceId, "connected")

    override fun onInputDeviceRemoved(deviceId: Int) {
        appContext?.let { LaunchDiagnostics.record(it, "External input device disconnected") }
    }

    override fun onInputDeviceChanged(deviceId: Int) = reportDevice(deviceId, "changed")

    private fun reportConnectedDevices() {
        val found = ArrayList<String>()
        var mouse = false
        manager?.inputDeviceIds?.forEach { id ->
            InputDevice.getDevice(id)?.let { dev ->
                describe(dev)?.let {
                    found += it
                    if (it.startsWith("mouse ")) mouse = true
                }
            }
        }
        hasExternalMouse = mouse
        val ctx = appContext ?: return
        LaunchDiagnostics.record(
            ctx,
            if (found.isEmpty()) "OTG input: no external keyboard, mouse, or controller detected"
            else "OTG input ready: " + found.joinToString(", ")
        )
    }

    private fun reportDevice(deviceId: Int, event: String) {
        val ctx = appContext ?: return
        val desc = InputDevice.getDevice(deviceId)?.let { describe(it) } ?: return
        if (desc.startsWith("mouse ")) hasExternalMouse = true
        LaunchDiagnostics.record(ctx, "OTG input $event: $desc")
    }

    private fun describe(device: InputDevice): String? {
        val s = device.sources
        val kind = when {
            (s and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (s and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK -> "controller"
            (s and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE -> "mouse"
            (s and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD -> "keyboard"
            else -> return null
        }
        return "$kind (${device.name}, ${if (device.isVirtual) "mirrored" else "external"})"
    }
}
