package io.github.airktcher27.umbral

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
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
/**
 * OPCIONAL. Solo hace falta para bloquear sitios en el navegador: lee la barra de direcciones.
 * Mientras esté activo, algunas apps de bancos (Nu, por ejemplo) se niegan a abrir, porque cualquier
 * servicio de accesibilidad que no venga de Play Store puede leer la pantalla.
 * Las apps se bloquean igual sin él (ServicioUmbral, con «datos de uso»).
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

    }

    private var ultimaLecturaWeb = 0L

    override fun onServiceConnected() {
        Almacen.iniciar(this)
        Portero.accesibilidad = this
        ServicioUmbral.iniciar(this)
    }

    override fun onDestroy() {
        if (Portero.accesibilidad === this) Portero.accesibilidad = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(ev: AccessibilityEvent?) {
        ev ?: return
        try {
            val pkg = ev.packageName?.toString() ?: return
            if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                if (pkg == packageName) {
                    // La capa también es de Umbral: solo cuentan las pantallas de la app.
                    if (ev.className?.toString().orEmpty().endsWith("Activity")) Portero.alFrente(this, pkg, "accesibilidad")
                    return
                }
                Portero.alFrente(this, pkg, "accesibilidad")
            }
            if (pkg == Portero.paquete && pkg in NAVEGADORES) {
                val t = SystemClock.uptimeMillis()
                if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || t - ultimaLecturaWeb > 700) {
                    ultimaLecturaWeb = t
                    leerDominio(pkg)?.let { Portero.alDominio(this, it) }
                }
            }
        } catch (e: Throwable) {
            Diagnostico.error = "${e.javaClass.simpleName}: ${e.message}"
        }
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

}
