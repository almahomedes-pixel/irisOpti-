package io.sphynix.client

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.sphynix.client.Launcher.LaunchActivity

/** Punto de entrada del icono: abre la pantalla del lanzador. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, LaunchActivity::class.java))
        finish()
    }
}
