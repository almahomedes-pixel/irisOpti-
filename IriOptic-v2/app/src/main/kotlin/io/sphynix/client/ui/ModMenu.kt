package io.sphynix.client.ui

import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.ui.graphics.graphicsLayer
import io.sphynix.client.Launcher.EngineLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.irioptic.app.R
import io.sphynix.client.theme.IriColors
import io.sphynix.client.theme.IriOpticTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

// ---------------------------------------------------------------- menú nuevo

/** Menú de IriOptic dentro del juego: shaders primero, con animación de entrada y salida. */
@Composable
fun ModMenu(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(MenuSection.Shaders) }
    var state by remember { mutableStateOf(ShaderBridge.state()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var showFps by remember { mutableStateOf(MenuPrefs.showFps(context)) }
    var showHud by remember { mutableStateOf(MenuPrefs.showHud(context)) }
    var vsyncOff by remember { mutableStateOf(MenuPrefs.vsyncOff(context)) }
    var zoomButton by remember { mutableStateOf(MenuPrefs.zoomButton(context)) }
    var hooksFailed by remember { mutableStateOf(false) }
    var diag by remember { mutableStateOf(EngineDiagnosis()) }
    val stats = rememberSystemStats()
    val packIcon = remember { loadPackIcon(context) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) { progress.animateTo(1f, tween(120)) }
    LaunchedEffect(Unit) {
        while (true) {
            state = ShaderBridge.state()
            delay(2000)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            val log = withContext(Dispatchers.IO) { EngineLog.tail(context, 400) }
            diag = EngineDiagnosis.from(log)
            hooksFailed = diag.hooksFailed
            delay(8000)
        }
    }
    LaunchedEffect(vsyncOff) { ShaderBridge.setVsyncOff(vsyncOff) }

    fun close() {
        scope.launch {
            progress.animateTo(0f, tween(180))
            onDismiss()
        }
    }

    // Envía una orden al motor y avisa si el estado no cambió
    fun act(what: String, block: () -> Unit) {
        val before = state
        scope.launch {
            block()
            delay(400)
            val after = ShaderBridge.state()
            state = after
            notice = if (after == before) "Sin cambios: el motor no reconoció «$what»." else null
        }
    }

    // Elegir shader: pack-select; si el motor no lo toma, pack-apply; y se asegura de que los shaders queden
    // ACTIVADOS (antes un shader elegido con el interruptor general apagado nunca se veía en el juego).
    fun pick(id: String) {
        scope.launch {
            val before = state
            ShaderActions.selectPack(id)
            delay(500)
            var after = ShaderBridge.state()
            if (after.selected != id) {
                ShaderBridge.action("pack-apply", id)
                delay(500)
                after = ShaderBridge.state()
            }
            if (after.selected == id && !after.enabled) {
                ShaderActions.toggle("enabled")
                delay(500)
                after = ShaderBridge.state()
            }
            state = after
            notice = when {
                after.selected != id && after == before -> "El motor no aceptó ese shader. Prueba el botón «Gestor»."
                after.selected == id && !after.enabled -> "Shader elegido, pero el motor sigue apagado. Pulsa «Activar»."
                else -> null
            }
        }
    }

    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        IriOpticTheme(darkTheme = true) {
            // Sin oscurecer el juego detrás del menú
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect { window?.setDimAmount(0f) }
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density * 0.85f, base.fontScale)) {
            Box(
                Modifier.fillMaxWidth(0.72f).fillMaxHeight(0.85f)
                    .graphicsLayer { alpha = progress.value }
                    .clip(RoundedCornerShape(14.dp))
                    .background(IriColors.Outer)
                    .padding(10.dp)
            ) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TopBar(query, { query = it }, section == MenuSection.Shaders, stats.fps) { close() }
                    TabBar(section) { section = it }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        section.let { s ->
                            when (s) {
                                MenuSection.Shaders -> ShadersTab(
                                    state, query, notice, hooksFailed, diag, packIcon,
                                    onToggleEnabled = { act("activar shaders") { ShaderActions.toggle("enabled") } },
                                    onPick = { id -> pick(id) },
                                    onRescan = { act("rescan") { ShaderActions.rescan() } },
                                    onToggle = { name -> act("toggle $name") { ShaderActions.toggle(name) } },
                                    onValue = { k, v -> act("$k=$v") { ShaderActions.setValue(k, v) } },
                                    onReset = { act("reset_options") { ShaderActions.resetOptions() } },
                                    onProfile = { id -> act("profile $id") { ShaderActions.applyProfile(id) } },
                                    onReload = { scope.launch { ShaderActions.reload(); delay(600); state = ShaderBridge.state() } },
                                    onFixVibrant = {
                                        PerformanceSettings.setPending(context, PerformanceSettings.KEY_GRAPHICS_MODE, "1")
                                        PerformanceSettings.setPending(context, PerformanceSettings.KEY_FANCY, "1")
                                        notice = "Listo: al próximo arranque de Minecraft el modo gráfico será Fancy. Ciérralo y ábrelo de nuevo."
                                    }
                                )
                                MenuSection.Performance -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column(Modifier.width(220.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                                        PerformancePanel(stats)
                                    }
                                    Column(
                                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        PerformanceContent(
                                            stats, state, showFps, showHud, vsyncOff,
                                            onFps = { showFps = it; MenuPrefs.setShowFps(context, it) },
                                            onHud = { showHud = it; MenuPrefs.setShowHud(context, it) },
                                            onVsync = { vsyncOff = it; MenuPrefs.setVsyncOff(context, it) }
                                        )
                                    }
                                }
                                MenuSection.Display -> Column(
                                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    DisplayContent(zoomButton) {
                                        zoomButton = it
                                        MenuPrefs.setZoomButton(context, it)
                                        FloatingOverlayInput.zoomButtonShown = it
                                    }
                                }
                                MenuSection.About -> Column(
                                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) { AboutContent() }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun TopBar(query: String, onQuery: (String) -> Unit, showSearch: Boolean, fps: Int, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(R.drawable.irioptic_logo), null, Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
        Text("IriOptic", color = IriColors.Cream, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (showSearch) {
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = TextStyle(color = IriColors.Cream, fontSize = 13.sp),
                cursorBrush = SolidColor(IriColors.Coral),
                modifier = Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp)).background(IriColors.Card).padding(horizontal = 12.dp),
                decorationBox = { inner ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Search, null, tint = IriColors.Muted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text("Buscar shader", color = IriColors.Muted, fontSize = 13.sp)
                            inner()
                        }
                    }
                }
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        Pill("$fps FPS")
        Box(
            Modifier.size(38.dp).clip(CircleShape).border(1.dp, IriColors.Coral, CircleShape).clickable { onClose() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Close, "Cerrar", tint = IriColors.Coral) }
    }
}

@Composable
private fun TabBar(section: MenuSection, onSelect: (MenuSection) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MenuSection.entries.forEach { s ->
            val sel = s == section
            val bg by animateColorAsState(if (sel) IriColors.Coral else IriColors.Card, label = "tab")
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(bg).clickable { onSelect(s) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(s.icon, null, tint = if (sel) IriColors.Cream else IriColors.Muted, modifier = Modifier.size(18.dp))
                Text(s.title, color = if (sel) IriColors.Cream else IriColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ------------------------------------------------------------------- shaders

@Composable
private fun ShadersTab(
    state: ShaderState, query: String, notice: String?, hooksFailed: Boolean, diag: EngineDiagnosis, icon: ImageBitmap?,
    onToggleEnabled: () -> Unit, onPick: (String) -> Unit, onRescan: () -> Unit,
    onToggle: (String) -> Unit, onValue: (String, String) -> Unit, onReset: () -> Unit,
    onProfile: (String) -> Unit, onReload: () -> Unit, onFixVibrant: () -> Unit
) {
    val vibrant = diag.vibrant || state.status.contains("Vibrant", ignoreCase = true)
    val packs = state.packs.filter { query.isBlank() || it.second.contains(query, ignoreCase = true) }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Izquierda: la lista de shaders, grande y lo primero que se ve
        Column(Modifier.weight(1.7f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Shaders instalados (${state.packs.size})", "Reescanear", onRescan)
            if (packs.isEmpty()) {
                Text(
                    if (state.packs.isEmpty()) "No hay shaders. Copia packs a la carpeta de shaderpacks y pulsa Reescanear."
                    else "Ningún shader coincide con la búsqueda.",
                    color = IriColors.Muted, fontSize = 12.sp
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(140.dp),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(packs) { i, pack ->
                        ShaderCard(i, pack.second, pack.first == state.selected) { onPick(pack.first) }
                    }
                }
            }
        }

        // Derecha: shader activo y ajustes
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hooksFailed) WarningCard("El motor no pudo conectarse al render de tu versión de Minecraft, así que los shaders no se verán. Prueba con la 1.26.62 o 1.26.52.")
            if (vibrant) WarningCard(
                "Minecraft tiene Vibrant Visuals activado y el motor pausa los shaders. En Minecraft: Ajustes > Vídeo > " +
                    "Modo gráfico = Fancy. O pulsa el botón de abajo y reinicia el juego.",
                "Poner Fancy al reiniciar", onFixVibrant
            )
            ActiveCard(state, icon, onToggleEnabled, onReload)
            if (diag.problems.isNotEmpty()) DiagnosisCard(diag.problems)
            if (notice != null) Text(notice, color = IriColors.Salmon, fontSize = 12.sp)

            if (state.profiles.isNotEmpty()) {
                Text("Perfiles", color = IriColors.Muted, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.profiles.forEach { (id, label) ->
                        val on = id == state.profile
                        Pill(label, if (on) IriColors.Coral else IriColors.Card, if (on) IriColors.Cream else IriColors.Muted) { onProfile(id) }
                    }
                }
            }

            SectionTitle("Ajustes de shader", "Restablecer", onReset)
            Tile(Modifier.fillMaxWidth()) { SwitchRow("Sombras", state.shadows) { onToggle("shadows") } }
            Tile(Modifier.fillMaxWidth()) { SwitchRow("Sombra del jugador", state.playerShadow) { onToggle("playerShadow") } }
            Tile(Modifier.fillMaxWidth()) { SwitchRow("Sombras suaves", state.smoothShadows) { onToggle("smoothShadows") } }
            Tile(Modifier.fillMaxWidth()) { SwitchRow("Balanceo (swaying)", state.swaying) { onToggle("swaying") } }
            ChipRow("Escala de render", listOf("auto", "0.5", "0.75", "1.0"), state.renderScale) { onValue("renderScale", it) }
            ChipRow("Resolución de sombras", listOf("1024", "2048", "4096"), state.perf("shadowMapSize", "")) { onValue("shadowMapSize", it) }
            ChipRow("Límite de FPS", listOf("30", "45", "60", "90"), state.perf("fpsCap", "")) { onValue("fpsCap", it) }
            val dyn = state.perf("dynamicResolution", "false").lowercase() in listOf("true", "1", "on")
            Tile(Modifier.fillMaxWidth()) {
                SwitchRow("Resolución dinámica (depende del motor)", dyn) { onValue("dynamicResolution", if (dyn) "false" else "true") }
            }
        }
    }
}

@Composable
private fun ActiveCard(state: ShaderState, icon: ImageBitmap?, onToggle: () -> Unit, onReload: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(IriColors.Coral, Color(0xFFB8403F), IriColors.Card)))
    ) {
        if (icon != null) {
            Image(icon, null, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(64.dp).alpha(0.9f))
        }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Pill(if (state.enabled) "Activo" else "Desactivado")
            Text(
                state.selectedLabel, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.7f)
            )
            Text(
                state.status.ifBlank { "Elige un shader de la lista" },
                color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.7f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(if (state.enabled) "Desactivar" else "Activar", IriColors.Ink, IriColors.Cream, onToggle)
                Pill("Recargar", Color.White.copy(alpha = 0.2f), Color.White, onReload)
                Pill("Gestor", Color.White.copy(alpha = 0.2f), Color.White) { ShaderBridge.openManager() }
            }
        }
    }
}

@Composable
private fun WarningCard(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF7A1F1F)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text, color = Color.White, fontSize = 12.sp)
        if (action != null && onAction != null) Pill(action, IriColors.Cream, IriColors.Ink, onAction)
    }
}

/** Últimas líneas del registro del motor que explican por qué un shader no se ve. */
@Composable
private fun DiagnosisCard(problems: List<String>) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IriColors.Card).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("Diagnóstico del motor", color = IriColors.Cream, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        problems.forEach { Text("• $it", color = IriColors.Salmon, fontSize = 11.sp) }
    }
}

@Composable
private fun ShaderCard(index: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    val hue = (abs(label.hashCode()) % 360).toFloat()
    val c1 = Color.hsv(hue, 0.55f, 0.85f)
    val c2 = Color.hsv((hue + 40f) % 360f, 0.7f, 0.35f)
    val enter = remember { Animatable(0f) }
    LaunchedEffect(label) {
        delay((index % 12) * 35L)
        enter.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
    }
    val sel by animateFloatAsState(if (selected) 1.04f else 1f, label = "sel")
    Box(
        Modifier.fillMaxWidth().height(96.dp)
            .graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 36f
                scaleX = sel
                scaleY = sel
            }
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(c1.copy(alpha = 0.9f), c2)))
            .then(if (selected) Modifier.border(2.dp, IriColors.Cream, RoundedCornerShape(20.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        if (selected) Icon(Icons.Filled.CheckCircle, null, tint = IriColors.Cream, modifier = Modifier.align(Alignment.TopEnd).size(20.dp))
        Text(
            label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart)
        )
    }
}

@Composable
private fun PerformanceContent(
    s: SystemStats.Snapshot, state: ShaderState, showFps: Boolean, showHud: Boolean, vsyncOff: Boolean,
    onFps: (Boolean) -> Unit, onHud: (Boolean) -> Unit, onVsync: (Boolean) -> Unit
) {
    val context = LocalContext.current
    SectionTitle("Medidores en vivo")
    val cards = listOf(
        "CPU (uso del juego)" to "${s.cpuPercent}%",
        "CPU (frecuencia)" to (s.cpuMhz?.let { "$it MHz" } ?: "N/D"),
        "GPU (carga)" to (s.gpuPercent?.let { "$it%" } ?: "N/D"),
        "GPU (frecuencia)" to (s.gpuMhz?.let { "$it MHz" } ?: "N/D"),
        "Temperatura" to (s.tempC?.let { "%.1f °C".format(it) + if (s.thermal.isNotEmpty()) " · ${s.thermal}" else "" } ?: "N/D"),
        "RAM" to (if (s.ramTotalMb > 0) "${s.ramUsedMb} / ${s.ramTotalMb} MB" else "N/D")
    )
    cards.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (label, value) ->
                Tile(Modifier.weight(1f)) {
                    Column {
                        Text(label, color = IriColors.Muted, fontSize = 11.sp)
                        Text(value, color = IriColors.Cream, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    if (s.gpuPercent == null) {
        Text("N/D en la GPU: Android 10 suele bloquear esa lectura. No es un fallo de la app.", color = IriColors.Muted, fontSize = 11.sp)
    }

    SectionTitle("Historial de FPS (${s.frameMs.let { "%.1f".format(it) }} ms por fotograma)")
    Tile(Modifier.fillMaxWidth()) { Sparkline(s.fpsHistory) }

    SectionTitle("Opciones")
    Tile(Modifier.fillMaxWidth()) { SwitchRow("Mostrar FPS en pantalla", showFps, onFps) }
    Tile(Modifier.fillMaxWidth()) { SwitchRow("HUD con CPU / GPU / temperatura", showHud, onHud) }
    Tile(Modifier.fillMaxWidth()) { SwitchRow("Desactivar VSync (más FPS, posible tearing)", vsyncOff, onVsync) }

    SectionTitle("Ajustes del juego (al próximo arranque)")
    var view by remember { mutableStateOf(PerformanceSettings.pending(context)[PerformanceSettings.KEY_VIEW_DISTANCE] ?: "") }
    ChipRow("Distancia de render", listOf("4", "6", "8", "12"), view) {
        view = it; PerformanceSettings.setPending(context, PerformanceSettings.KEY_VIEW_DISTANCE, it)
    }
    var max by remember { mutableStateOf(PerformanceSettings.pending(context)[PerformanceSettings.KEY_MAX_FPS] ?: "") }
    ChipRow("FPS máximos del juego", listOf("30", "45", "60", "90"), max) {
        max = it; PerformanceSettings.setPending(context, PerformanceSettings.KEY_MAX_FPS, it)
    }
}

@Composable
private fun PerformancePanel(s: SystemStats.Snapshot) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(IriColors.Panel).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Tu rendimiento", color = IriColors.Cream, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.fillMaxWidth())
        FpsRing(s.fps)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatDot("CPU", "${s.cpuPercent}%", IriColors.Coral)
            StatDot("GPU", s.gpuPercent?.let { "$it%" } ?: "N/D", IriColors.Yellow)
            StatDot("TEMP", s.tempC?.let { "${it.toInt()}°" } ?: "N/D", IriColors.Purple)
        }
    }
}

@Composable
private fun FpsRing(fps: Int) {
    val fraction by animateFloatAsState((fps / 120f).coerceIn(0f, 1f), label = "fps")
    Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White.copy(alpha = 0.12f), 135f, 270f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(
                Brush.linearGradient(listOf(IriColors.Purple, IriColors.Coral, IriColors.Cream)),
                135f, 270f * fraction, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("FPS", color = IriColors.Muted, fontSize = 10.sp)
            Text("$fps", color = IriColors.Cream, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatDot(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Text(value, color = IriColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = IriColors.Muted, fontSize = 10.sp)
    }
}

@Composable
private fun Sparkline(values: List<Int>) {
    Canvas(Modifier.fillMaxWidth().height(70.dp)) {
        if (values.size < 2) return@Canvas
        val top = (values.maxOrNull() ?: 60).coerceAtLeast(60).toFloat()
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height - size.height * (v / top)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, IriColors.Coral, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ------------------------------------------------------------ pantalla / info

@Composable
private fun DisplayContent(zoomButton: Boolean, onZoomButton: (Boolean) -> Unit) {
    SectionTitle("Botones flotantes")
    Tile(Modifier.fillMaxWidth()) { SwitchRow("Botón de zoom", zoomButton, onZoomButton) }
    Text("Zoom: botón flotante, tecla C (con ratón), rueda del ratón o pellizco.", color = IriColors.Muted, fontSize = 12.sp)
    Pill("Restablecer posición de los botones", IriColors.Card, IriColors.Cream) {
        FloatingOverlayInput.menuButtonOffset = Offset(700f, 10f)
        FloatingOverlayInput.zoomButtonOffset = Offset(24f, 220f)
    }
}

@Composable
private fun AboutContent() {
    val context = LocalContext.current
    var report by remember { mutableStateOf("Todavía no analizaste ningún pack ZIP.") }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            report = "Copiando y analizando ZIP…"
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                val result = runCatching {
                    val temp = java.io.File(context.cacheDir, "rust_pack_inspect.zip")
                    context.contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { output -> input.copyTo(output) } }
                        ?: error("No se pudo abrir el archivo seleccionado")
                    RustBridge.inspectPackSafe(temp.absolutePath)
                }.getOrElse { "ERROR: ${it.message ?: "falló el análisis"}" }
                withContext(Dispatchers.Main) { report = result; busy = false }
            }
        }
    }
    SectionTitle("IriOptic 1.0 · Rust Core")
    Text("Lanzador de Minecraft Bedrock con motor de shaders, zoom y medidores de rendimiento.", color = IriColors.Cream, fontSize = 13.sp)
    Text("Necesita Minecraft Bedrock instalado: usa sus archivos, no los incluye.", color = IriColors.Muted, fontSize = 12.sp)
    Spacer(Modifier.height(8.dp))
    Text("Rust JNI: ${RustBridge.versionSafe()}", color = IriColors.Cream, fontSize = 12.sp)
    Text("Herramienta nativa para inspeccionar shaderpacks ZIP. Esto todavía no reemplaza el renderizador Sphynix ni promete más FPS.", color = IriColors.Muted, fontSize = 12.sp)
    Text(if (busy) "Analizando…" else "Analizar shaderpack ZIP", color = IriColors.Coral, fontWeight = FontWeight.Bold,
        modifier = Modifier.clickable(enabled = !busy) { picker.launch(arrayOf("application/zip", "application/octet-stream")) }.padding(vertical = 8.dp))
    Text(report, color = IriColors.Cream, fontSize = 12.sp)
}

@Composable
private fun ProfileRail(state: ShaderState, onPick: (String) -> Unit) {
    Column(
        Modifier.width(52.dp).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(IriColors.Panel)
            .verticalScroll(rememberScrollState()).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        state.profiles.forEach { (id, label) ->
            val sel = id == state.profile
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(if (sel) IriColors.Coral else IriColors.Card)
                    .clickable { onPick(id) },
                contentAlignment = Alignment.Center
            ) { Text(label.take(1).uppercase(), color = IriColors.Cream, fontWeight = FontWeight.Bold) }
        }
    }
}

// ------------------------------------------------------------ piezas comunes

@Composable
private fun SectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = IriColors.Cream, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (action != null) {
            Text(action, color = IriColors.Muted, fontSize = 12.sp, modifier = Modifier.clickable { onAction?.invoke() })
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color = IriColors.Cream, fg: Color = IriColors.Ink, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) { Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Tile(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(IriColors.Card).padding(horizontal = 12.dp, vertical = 8.dp)) { content() }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = IriColors.Cream, fontSize = 13.sp, modifier = Modifier.weight(1f))
        IriSwitch(checked, onChange)
    }
}

@Composable
private fun MiniToggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IriColors.Panel).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = IriColors.Cream, fontSize = 12.sp, modifier = Modifier.weight(1f))
        IriSwitch(checked, onChange)
    }
}

@Composable
private fun IriSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange, modifier = Modifier.scale(0.8f),
        colors = SwitchDefaults.colors(
            checkedThumbColor = IriColors.Cream, checkedTrackColor = IriColors.Coral,
            uncheckedThumbColor = IriColors.Muted, uncheckedTrackColor = IriColors.Panel, uncheckedBorderColor = IriColors.Muted
        )
    )
}

@Composable
private fun ChipRow(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = IriColors.Muted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { o ->
                val sel = o == selected
                Pill(o, if (sel) IriColors.Coral else IriColors.Card, if (sel) IriColors.Cream else IriColors.Muted) { onSelect(o) }
            }
        }
    }
}

private fun loadPackIcon(context: Context): ImageBitmap? = try {
    context.assets.open("sphynix/pack_icon.png").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap() }
} catch (_: Throwable) { null }
