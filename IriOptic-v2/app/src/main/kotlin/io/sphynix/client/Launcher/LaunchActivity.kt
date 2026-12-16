package io.sphynix.client.Launcher

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import io.irioptic.app.R
import io.sphynix.client.theme.IriOpticTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pantalla de inicio: comprueba Minecraft, carga librerías y entrega el control a MinecraftActivity. */
class LaunchActivity : ComponentActivity() {

    private var handedOffToMinecraft = false
    private var busy by mutableStateOf(false)
    private var status by mutableStateOf("Listo para jugar")
    private var report by mutableStateOf<LaunchDiagnostics.CrashReport?>(null)
    private var storageOk by mutableStateOf(true)
    private var mcVersion by mutableStateOf<String?>(null)
    private var mcInstalled by mutableStateOf(true)
    private var engineLog by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LaunchDiagnostics.install(applicationContext)
        // Un arranque anterior que nunca terminó = crash nativo: generamos informe
        report = LaunchDiagnostics.recoverInterruptedLaunch(applicationContext)
            ?: LaunchDiagnostics.consumePendingReport(applicationContext)

        setContent {
            IriOpticTheme(darkTheme = true) {
                LaunchScreen(
                    busy = busy,
                    status = status,
                    storageOk = storageOk,
                    report = report,
                    mcInstalled = mcInstalled,
                    mcVersion = mcVersion,
                    engineLog = engineLog,
                    onPlay = { lifecycleScope.launch { openMinecraft() } },
                    onGrantStorage = { SharedGameStorage.requestAccess(this) },
                    onShare = { r -> LaunchDiagnostics.share(this, r) },
                    onDismissReport = { report = null },
                    onToggleEngineLog = {
                        if (engineLog != null) engineLog = null
                        else lifecycleScope.launch {
                            engineLog = withContext(Dispatchers.IO) { EngineLog.tail(applicationContext) }
                        }
                    },
                    onShareEngineLog = { EngineLog.share(this) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        storageOk = SharedGameStorage.hasAccess(this)
        val detected = GamePackageManager.detectInstalled(this)
        mcInstalled = detected != null
        mcVersion = detected?.second
    }

    override fun onDestroy() {
        if (isFinishing && !handedOffToMinecraft) {
            LaunchDiagnostics.cancel(applicationContext, "Launch cancelled before Minecraft started")
        }
        super.onDestroy()
    }

    private suspend fun openMinecraft() {
        if (busy) return
        busy = true
        val app = applicationContext
        try {
            LaunchDiagnostics.begin(app)
            status = "Buscando Minecraft…"
            val manager = withContext(Dispatchers.IO) { GamePackageManager.getInstance(app) }
            LaunchDiagnostics.record(app, "Found Minecraft ${manager.versionName ?: "?"}")

            status = "Preparando almacenamiento…"
            val moved = withContext(Dispatchers.IO) { SharedGameStorage.migratePrivateGameData(app) }
            if (moved > 0) LaunchDiagnostics.record(app, "Migrated $moved files to shared storage")

            status = "Cargando librerías…"
            for (lib in manager.requiredLibraryNames) {
                val r = withContext(Dispatchers.IO) { manager.loadLibrary(lib) }
                LaunchDiagnostics.record(
                    app,
                    (if (r.loaded) "Loaded " else "FAILED to load ") + "$lib (${r.failure ?: r.source})",
                    !r.loaded
                )
                status = "Cargando $lib"
                delay(80)
            }

            status = "Iniciando núcleo IriOptic…"
            withContext(Dispatchers.IO) { System.loadLibrary("Sphynix") }
            LaunchDiagnostics.record(app, "Loaded libSphynix.so")

            handedOffToMinecraft = true
            startActivity(Intent(this, MinecraftActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        } catch (t: Throwable) {
            handleFailure(t)
        } finally {
            busy = false
        }
    }

    private fun handleFailure(error: Throwable) {
        Log.e("LaunchActivity", "Pre-launch failed", error)
        status = if (error is IllegalStateException && error.message == "Minecraft not found")
            "No encuentro Minecraft Bedrock instalado. Instálalo y vuelve a intentarlo."
        else "Error al preparar el arranque: ${error.message}"
        report = LaunchDiagnostics.saveFailure(applicationContext, "Pre-launch failed", error)
        LaunchDiagnostics.consumePendingReport(applicationContext) // ya lo mostramos nosotros
    }
}

@Composable
fun LaunchScreen(
    busy: Boolean,
    status: String,
    storageOk: Boolean,
    report: LaunchDiagnostics.CrashReport?,
    mcInstalled: Boolean,
    mcVersion: String?,
    engineLog: String?,
    onPlay: () -> Unit,
    onGrantStorage: () -> Unit,
    onShare: (LaunchDiagnostics.CrashReport) -> Unit,
    onDismissReport: () -> Unit,
    onToggleEngineLog: () -> Unit,
    onShareEngineLog: () -> Unit
) {
    val entries by LaunchDiagnostics.entries.collectAsState()
    val versionKnown = mcVersion != null &&
        GamePackageManager.ENGINE_MENTIONED_VERSIONS.any { mcVersion.startsWith(it) }

    Surface(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(painterResource(R.drawable.irioptic_logo), contentDescription = "IriOptic", modifier = Modifier.size(96.dp))
                Spacer(Modifier.height(12.dp))
                Text("IriOptic", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(status, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        !mcInstalled -> "Minecraft Bedrock: no instalado"
                        mcVersion != null -> "Minecraft Bedrock $mcVersion"
                        else -> "Minecraft Bedrock instalado"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (mcInstalled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                )
                if (mcInstalled && mcVersion != null && !versionKnown) {
                    Text(
                        "El motor menciona las versiones " + GamePackageManager.ENGINE_MENTIONED_VERSIONS.joinToString(" y ") +
                            ". Con otra versión puede fallar al arrancar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                if (busy) {
                    CircularProgressIndicator()
                } else {
                    Button(onClick = onPlay, enabled = mcInstalled, modifier = Modifier.width(220.dp)) { Text("Jugar") }
                }
                if (!storageOk) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onGrantStorage) { Text("Dar acceso a archivos") }
                    Text(
                        "Sin este permiso tus mundos y packs se guardan en el almacenamiento privado de la app.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onToggleEngineLog) {
                    Text(if (engineLog == null) "Registro del motor" else "Ocultar registro del motor")
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (report != null) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Informe de fallo guardado", fontWeight = FontWeight.Bold)
                            Text(report.reason, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onShare(report) }) { Text("Compartir") }
                                OutlinedButton(onClick = onDismissReport) { Text("Cerrar") }
                            }
                        }
                    }
                }
                if (engineLog != null) {
                    Text("Registro del motor", style = MaterialTheme.typography.titleSmall)
                    Card(Modifier.fillMaxWidth().weight(1f)) {
                        Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState())) {
                            Text(engineLog, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onShareEngineLog) { Text("Compartir registro") }
                        }
                    }
                } else {
                    Text("Diario de arranque", style = MaterialTheme.typography.titleSmall)
                    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                        items(entries) { e ->
                            Text(
                                "${e.time}  ${e.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (e.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
