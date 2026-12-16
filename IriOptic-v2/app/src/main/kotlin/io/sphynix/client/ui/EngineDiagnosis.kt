package io.sphynix.client.ui

/** Resume el registro del motor (iriOptic-log.txt) en avisos que se entienden. */
data class EngineDiagnosis(
    val hooksFailed: Boolean = false,
    val vibrant: Boolean = false,
    val problems: List<String> = emptyList()
) {
    companion object {
        fun from(log: String): EngineDiagnosis {
            val problems = mutableListOf<String>()
            val hooks = log.contains("could not attach")
            val vibrant = log.contains("Vibrant Visuals is on")
            if (log.contains("missing GLES entry points")) problems += "Faltan funciones GLES: el dispositivo o el driver no es compatible."
            if (log.contains("no program compiled")) problems += "Ningún programa del shader compiló: ese shader no es compatible con tu GPU."
            Regex("compiled (\\d+) of (\\d+) programs \\((\\d+) failed\\)").findAll(log).lastOrNull()?.let {
                val (ok, total, failed) = it.destructured
                if (failed != "0") problems += "Compilaron $ok de $total programas ($failed fallaron)."
            }
            Regex("saved pack (.+) is gone").findAll(log).lastOrNull()?.let {
                problems += "El shader guardado (${it.groupValues[1]}) ya no está en la carpeta shaderpacks."
            }
            if (log.contains("the GPU reset the context")) problems += "La GPU reinició el contexto: baja la resolución de sombras o la escala."
            return EngineDiagnosis(hooks, vibrant, problems.takeLast(4))
        }
    }
}
