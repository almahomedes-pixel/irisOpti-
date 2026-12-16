package io.sphynix.client

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import io.sphynix.client.Launcher.MinecraftActivity
import java.util.Locale

/** Recibe .mcpack/.mcaddon/.mcworld/.mctemplate y se los pasa a Minecraft. */
class IntentHandler : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        finish()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val uri = incomingUri(intent) ?: return
        if (!isMinecraftPack(uri)) return

        val flags = intent.flags
        val grant = flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        if ("content".equals(uri.scheme, ignoreCase = true) && grant != 0) {
            try { contentResolver.takePersistableUriPermission(uri, grant) } catch (_: SecurityException) {}
        }

        val forward = Intent(this, MinecraftActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = uri
            clipData = ClipData.newRawUri("Minecraft pack", uri)
            // 603979777 = NEW_TASK | SINGLE_TOP | CLEAR_TOP | GRANT_READ (como el original)
            addFlags((flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) or 603979777)
        }
        startActivity(forward)
    }

    @Suppress("DEPRECATION")
    private fun incomingUri(intent: Intent): Uri? = when (intent.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        else -> null
    }

    private fun isMinecraftPack(uri: Uri): Boolean {
        val name = displayName(uri)?.lowercase(Locale.ROOT) ?: return true
        return name.endsWith(".mcpack") || name.endsWith(".mcaddon") ||
            name.endsWith(".mcworld") || name.endsWith(".mctemplate")
    }

    private fun displayName(uri: Uri): String? {
        if ("content".equals(uri.scheme, ignoreCase = true)) {
            try {
                contentResolver.query(uri, arrayOf("_display_name"), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val i = c.getColumnIndex("_display_name")
                        if (i >= 0 && !c.isNull(i)) return c.getString(i)
                    }
                }
            } catch (_: SecurityException) {}
        }
        return uri.lastPathSegment
    }
}
