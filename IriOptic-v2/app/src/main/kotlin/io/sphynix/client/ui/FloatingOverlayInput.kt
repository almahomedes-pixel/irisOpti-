package io.sphynix.client.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/** Estado compartido de los botones flotantes (menú y zoom). */
object FloatingOverlayInput {
    var menuButtonOffset by mutableStateOf(Offset(700f, 10f))
    var zoomButtonOffset by mutableStateOf(Offset(24f, 220f))
    var controlsEnabled by mutableStateOf(true)
    var zoomButtonShown by mutableStateOf(true)
    var onMenuTap: (() -> Unit)? = null
}
