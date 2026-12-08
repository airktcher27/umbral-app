package io.github.airktcher27.umbral

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * El portero. Mira qué app queda delante (y, en los navegadores, qué dominio muestra la barra de direcciones)
 * y, si el modo activo lo bloquea y no hay pase, manda al inicio y abre la pantalla de bloqueo.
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
        )

        fun habilitado(ctx: Context): Boolean {
            val lista = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val yo = ComponentName(ctx, ServicioBloqueo::class.java)
            return lista.split(':').any { ComponentName.unflattenFromString(it) == yo }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var paquete = ""
    private var dominio = ""
    private var ultimaClave = ""
    private var ultimoBloqueo = 0L
    private var ultimaLecturaWeb = 0L

    private val tic = object : Runnable {
        override fun run() {
            revisarTiempo()
            handler.postDelayed(this, if (Almacen.actual.pases.isEmpty()) 15_000L else 5_000L)
        }
    }

    override fun onServiceConnected() {
        Almacen.iniciar(this)
        Avisos.canal(this)
        handler.post(tic)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tic)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(ev: AccessibilityEvent?) {
        ev ?: return
        val pkg = ev.packageName?.toString() ?: return
        if (pkg == packageName) return

        if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (ignorable(pkg)) return
            if (pkg != paquete) {
                paquete = pkg
                dominio = ""
            }
            evaluar()
        }

        if (pkg == paquete && pkg in NAVEGADORES) {
            val t = SystemClock.uptimeMillis()
            if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || t - ultimaLecturaWeb > 700) {
                ultimaLecturaWeb = t
                val d = leerDominio(pkg)
                if (d != null && d != dominio) {
                    dominio = d
                    evaluar()
                }
            }
        }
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

    private fun claveActual(): String? = when {
        paquete.isEmpty() -> null
        dominio.isNotEmpty() -> "web:$dominio"
        else -> "app:$paquete"
    }

    private fun evaluar() {
        val e = Almacen.actual
        val t = Motor.ahora()
        val a = Motor.activo(e, t) ?: return
        if (!a.modo.bloquea) return

        if (paquete in a.modo.apps) {
            val clave = "app:$paquete"
            if (!Motor.tienePase(e, clave, t)) bloquear(clave, Apps.etiqueta(this, paquete), a)
            return
        }
        if (dominio.isNotEmpty()) {
            val sitio = a.modo.sitios.firstOrNull { Web.coincide(dominio, it) } ?: return
            val clave = "web:$sitio"
            if (!Motor.tienePase(e, clave, t)) bloquear(clave, sitio, a)
        }
    }

    private fun bloquear(clave: String, etiqueta: String, a: Activo) {
        val t = SystemClock.uptimeMillis()
        if (clave == ultimaClave && t - ultimoBloqueo < 2_500) return
        ultimaClave = clave
        ultimoBloqueo = t
        performGlobalAction(GLOBAL_ACTION_HOME)
        Motor.registrarBloqueo(a.modo.id, etiqueta)
        startActivity(BloqueoActivity.intent(this, clave, etiqueta, paquete))
    }

    private fun revisarTiempo() {
        Motor.revisar(this)
        val t = Motor.ahora()
        val actual = claveActual()
        val vencidos = Almacen.actual.pases.filter { it.hasta <= t }
        for (p in vencidos) {
            val enUso = when {
                p.clave.startsWith("web:") -> dominio.isNotEmpty() && Web.coincide(dominio, p.clave.removePrefix("web:"))
                else -> p.clave == actual
            }
            Motor.cerrarPase(p, if (enUso) "tarde" else "a tiempo")
        }
        evaluar()
    }
}
