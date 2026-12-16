package io.sphynix.client.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Speed
import androidx.compose.ui.graphics.vector.ImageVector

internal enum class MenuSection(val title: String, val icon: ImageVector) {
    Shaders("Shaders", Icons.Filled.Palette),
    Performance("Rendimiento", Icons.Filled.Speed),
    Display("Pantalla", Icons.Filled.Monitor),
    About("Acerca de", Icons.Filled.Info)
}
