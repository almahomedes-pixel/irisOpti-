package io.sphynix.client.Launcher

import android.view.InputDevice
import android.view.MotionEvent

object ScrcpyMouseLook {
    /** Ratón relativo (mirrored por scrcpy/DeX): fuente MOUSE_RELATIVE = 0x20004 */
    fun isRelativeMouse(event: MotionEvent): Boolean =
        (event.source and 131076) == 131076 || (event.source and InputDevice.SOURCE_MOUSE_RELATIVE) == InputDevice.SOURCE_MOUSE_RELATIVE
}
