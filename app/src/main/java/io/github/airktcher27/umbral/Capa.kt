package io.github.airktcher27.umbral

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * La pantalla de bloqueo como capa encima de la app bloqueada: con el permiso «Mostrar sobre otras apps»
 * (TYPE_APPLICATION_OVERLAY) o, si solo está el servicio de accesibilidad, como capa de accesibilidad.
 * No es una actividad: así no depende de los permisos de «abrir ventanas en segundo plano»
 * (que Xiaomi y otras marcas restringen) y aparece al instante.
 */
class Capa(private val servicio: Context, private val tipo: Int) {
    private val wm = servicio.getSystemService(WindowManager::class.java)
    private var vista: ComposeView? = null
    private var dueno: Dueno? = null

    /** La app o el sitio que la capa está tapando ahora. */
    var clave: String? = null
        private set

    val visible: Boolean get() = vista != null

    fun mostrar(clave: String, etiqueta: String, onVolver: () -> Unit, onPase: () -> Unit, onSalir: () -> Unit) {
        if (this.clave == clave && vista != null) return
        quitar()
        val d = Dueno().also { it.iniciar() }
        val v = ComposeView(servicio).apply {
            setViewTreeLifecycleOwner(d)
            setViewTreeSavedStateRegistryOwner(d)
            setContent {
                val e by Almacen.estado.collectAsState()
                UmbralTema(e.ajustes) { PantallaBloqueo(e, etiqueta, onVolver, onPase, onSalir) }
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            tipo,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        runCatching { wm.addView(v, lp) }.onFailure { d.destruir(); return }
        vista = v
        dueno = d
        this.clave = clave
    }

    fun quitar() {
        vista?.let { runCatching { wm.removeView(it) } }
        dueno?.destruir()
        vista = null
        dueno = null
        clave = null
    }
}

/** Compose necesita un ciclo de vida y un registro de estado; una capa no los trae, así que se los damos. */
private class Dueno : LifecycleOwner, SavedStateRegistryOwner {
    private val registro = LifecycleRegistry(this)
    private val controlador = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registro
    override val savedStateRegistry: SavedStateRegistry get() = controlador.savedStateRegistry

    fun iniciar() {
        controlador.performRestore(null)
        registro.currentState = Lifecycle.State.RESUMED
    }

    fun destruir() {
        registro.currentState = Lifecycle.State.DESTROYED
    }
}
