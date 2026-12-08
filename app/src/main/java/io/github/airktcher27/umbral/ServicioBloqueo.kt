package io.github.airktcher27.umbral

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo

/**
 * El portero. Mira qué app queda delante (y, en los navegadores, qué dominio muestra la barra de direcciones)
 * y, si el modo activo lo bloquea y no hay pase, la tapa con la capa de bloqueo.
 */
class ServicioBloqueo : AccessibilityService() {

    companion object {
        /** Navegador → ids de su barra de direcciones. */
        val NAVEGADORES = mapOf(
            "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
            "com.chrome.beta" to listOf("com.chrome.beta:id/url_bar"),
            "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
            "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
            "com.kiwibrowser.browser" to listOf("com.kiwibrowser.browser:id/url_bar"),
            "com.vivaldi.browser" to listOf("com.vivaldi.browser:id/url_bar"),
            "org.mozilla.firefox" to listOf("org.mozilla.firefox:id/mozac_browser_toolbar_url_view", "org.mozilla.firefox:id/url_bar_title"),
            "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
            "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
            "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
            "com.mi.globalbrowser" to listOf("com.mi.globalbrowser:id/url"),
        )

        fun habilitado(ctx: Context): Boolean {
            val lista = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val yo = ComponentName(ctx, ServicioBloqueo::class.java)
            return lista.split(':').any { ComponentName.unflattenFromString(it) == yo }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var capa: Capa
    private var paquete = ""
    private var dominio = ""
    private var ultimaLecturaWeb = 0L
    private var ultimaMirada = 0L

    private val tic = object : Runnable {
        override fun run() {
            revisarTiempo()
            handler.postDelayed(this, if (Almacen.actual.pases.isEmpty()) 10_000L else 4_000L)
        }
    }

    override fun onServiceConnected() {
        Almacen.iniciar(this)
        Avisos.canal(this)
        capa = Capa(this)
        handler.post(tic)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tic)
        if (::capa.isInitialized) capa.quitar()
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(ev: AccessibilityEvent?) {
        ev ?: return
        if (!::capa.isInitialized) return
        val tipo = ev.eventType
        val t = SystemClock.uptimeMillis()

        // No se confía en el aviso de «cambió la ventana» (algunas marcas, como Xiaomi, no lo mandan
        // al abrir una app desde el inicio): con cualquier cambio en pantalla se mira qué app está al frente.
        val cambioDeVentana = tipo == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || tipo == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        if (cambioDeVentana || t - ultimaMirada > 400) {
            ultimaMirada = t
            val delante = appDelante()
            if (delante != null && delante != paquete) {
                paquete = delante
                dominio = ""
                evaluar()
            } else if (cambioDeVentana) {
                evaluar()
            }
        }

        if (paquete in NAVEGADORES && ev.packageName?.toString() == paquete) {
            if (cambioDeVentana || t - ultimaLecturaWeb > 700) {
                ultimaLecturaWeb = t
                val d = leerDominio(paquete)
                if (d != null && d != dominio) {
                    dominio = d
                    evaluar()
                }
            }
        }
    }

    /**
     * La app que está al frente de verdad: la ventana de aplicación activa.
     * La capa de bloqueo no cuenta (es una ventana de accesibilidad); Umbral sí, para no taparse a sí mismo.
     */
    private fun appDelante(): String? {
        val ventanas = runCatching { windows }.getOrNull().orEmpty()
        val apps = ventanas.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val w = apps.firstOrNull { it.isActive } ?: apps.firstOrNull { it.isFocused }
        val pkg = runCatching { w?.root?.packageName?.toString() }.getOrNull()
            ?: runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            ?: return null
        return if (pkg != packageName && ignorable(pkg)) null else pkg
    }

    /** El teclado y la barra del sistema no cuentan como «la app de delante». */
    private fun ignorable(pkg: String): Boolean {
        if (pkg == "com.android.systemui") return true
        val teclado = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: return false
        return teclado.startsWith("$pkg/")
    }

    private fun leerDominio(pkg: String): String? {
        val raiz = rootInActiveWindow ?: return null
        for (id in NAVEGADORES[pkg].orEmpty()) {
            val nodo = raiz.findAccessibilityNodeInfosByViewId(id).firstOrNull() ?: continue
            if (nodo.isFocused) return null // estás escribiendo: no se juzga a medias
            val texto = nodo.text?.toString() ?: continue
            return Web.dominioDe(texto)
        }
        return null
    }

    /** Qué hay que tapar ahora mismo, o null si nada. */
    private fun bloqueoActual(): Triple<String, String, Activo>? {
        val e = Almacen.actual
        val t = Motor.ahora()
        val a = Motor.activo(e, t) ?: return null
        if (!a.modo.bloquea || paquete.isEmpty() || paquete == packageName) return null
        if (paquete in a.modo.apps) {
            val clave = "app:$paquete"
            return if (Motor.tienePase(e, clave, t)) null else Triple(clave, Apps.etiqueta(this, paquete), a)
        }
        if (dominio.isNotEmpty()) {
            val sitio = a.modo.sitios.firstOrNull { Web.coincide(dominio, it) } ?: return null
            val clave = "web:$sitio"
            return if (Motor.tienePase(e, clave, t)) null else Triple(clave, sitio, a)
        }
        return null
    }

    private fun evaluar() {
        val b = bloqueoActual()
        if (b == null) {
            if (capa.visible) capa.quitar()
            return
        }
        val (clave, etiqueta, a) = b
        if (capa.clave == clave) return
        Motor.registrarBloqueo(a.modo.id, etiqueta)
        capa.mostrar(
            clave, etiqueta,
            onVolver = {
                capa.quitar()
                performGlobalAction(GLOBAL_ACTION_HOME)
            },
            onPase = {
                Motor.darPase(this, clave, etiqueta)
                capa.quitar()
            },
            onSalir = {
                Motor.salir(this)
                capa.quitar()
            },
        )
    }

    /** Cada pocos segundos: confirma qué app está delante de verdad, cierra pases vencidos y revisa horarios. */
    private fun revisarTiempo() {
        Motor.revisar(this)
        appDelante()?.let { delante ->
            if (delante != paquete) {
                paquete = delante
                dominio = ""
            }
        }
        if (paquete in NAVEGADORES) leerDominio(paquete)?.let { dominio = it }
        val t = Motor.ahora()
        val vencidos = Almacen.actual.pases.filter { it.hasta <= t }
        for (p in vencidos) {
            val enUso = when {
                p.clave.startsWith("web:") -> dominio.isNotEmpty() && Web.coincide(dominio, p.clave.removePrefix("web:"))
                else -> p.clave == "app:$paquete"
            }
            Motor.cerrarPase(p, if (enUso) "tarde" else "a tiempo")
        }
        evaluar()
    }
}
