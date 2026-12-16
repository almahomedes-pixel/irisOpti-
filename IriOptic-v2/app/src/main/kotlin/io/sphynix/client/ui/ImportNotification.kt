package io.sphynix.client.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Aviso breve cuando llega un .mcpack/.mcworld/.mcaddon al juego. */
@Composable
fun MinecraftImportNotification(name: String, onDone: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(name) {
        delay(4500)
        onDone()
    }
    Card(modifier) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp), strokeWidth = 2.dp)
            Text("Importando en Minecraft: $name")
        }
    }
}
