package io.sphynix.client.ui

import org.json.JSONObject

/** Estado de shaders que devuelve libSphynix.so como JSON (nativeState). */
data class ShaderState(
    val packs: List<Pair<String, String>> = emptyList(),
    val selected: String = "",
    val enabled: Boolean = false,
    val renderScale: String = "auto",
    val shadows: Boolean = true,
    val playerShadow: Boolean = true,
    val smoothShadows: Boolean = true,
    val swaying: Boolean = true,
    val shadowCache: String = "auto",
    val status: String = "",
    val dir: String = "",
    val preset: String = "custom",
    val perf: Map<String, String> = emptyMap(),
    val profiles: List<Pair<String, String>> = emptyList(),
    val profile: String = ""
) {
    fun perf(key: String, default: String): String = perf[key]?.takeIf { it.isNotEmpty() } ?: default

    val selectedLabel: String
        get() = packs.firstOrNull { it.first == selected }?.second
            ?: if (selected.isEmpty()) "No pack selected" else selected

    companion object {
        val PERF_KEYS = listOf(
            "shadowMapSize", "shadowDistanceLimit", "shadowEvery", "shadowSkipSmall",
            "dynamicResolution", "resolutionMin", "resolutionMax", "resolutionTarget",
            "upscaler", "sharpness", "fpsCap"
        )

        private fun pairs(o: JSONObject, key: String): List<Pair<String, String>> {
            val arr = o.optJSONArray(key) ?: return emptyList()
            return List(arr.length()) { i ->
                val e = arr.getJSONObject(i)
                val id = e.optString("id")
                id to e.optString("label", e.optString("name", id))
            }
        }

        fun parse(json: String): ShaderState {
            val o = JSONObject(json)
            return ShaderState(
                packs = pairs(o, "packs"),
                selected = o.optString("selected"),
                enabled = o.optBoolean("enabled"),
                renderScale = o.optString("renderScale", "auto"),
                shadows = o.optBoolean("shadows", true),
                playerShadow = o.optBoolean("playerShadow", true),
                smoothShadows = o.optBoolean("smoothShadows", true),
                swaying = o.optBoolean("swaying", true),
                shadowCache = o.optString("shadowCache", "auto"),
                status = o.optString("status"),
                dir = o.optString("dir"),
                preset = o.optString("preset", "custom"),
                perf = PERF_KEYS.associateWith { o.optString(it, "") },
                profiles = pairs(o, "profiles"),
                profile = o.optString("profile", "")
            )
        }
    }
}
