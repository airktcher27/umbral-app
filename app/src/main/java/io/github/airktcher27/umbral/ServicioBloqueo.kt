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

        /** true mientras el servicio corre en primer plano (Xiaomi y otras marcas no lo congelan así). */
        @Volatile var enPrimerPlano = false

        @Volatile var instancia: ServicioBloqueo? = null

        /** Tras cambiar el código o activar la sincronización en Ajustes. */
        fun reiniciarSincro(ctx: Context) {
            val s = instancia
            if (s != null) s.escucharPc() else Sincro.detener()
        }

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
            try {
                revisarTiempo()
            } catch (e: Throwable) {
                Diagnostico.error = "${e.javaClass.simpleName}: ${e.message}"
            }
            val ahora = System.currentTimeMillis()
            if (Diagnostico.tic != 0L) {
                val pausa = (ahora - Diagnostico.tic) / 1000
                if (pausa > Diagnostico.mayorPausa) {
                    Diagnostico.mayorPausa = pausa
                    Diagnostico.mayorPausaA = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date(ahora))
                }
            }
            Diagnostico.tic = ahora
            handler.postDelayed(this, if (Almacen.actual.pases.isEmpty()) 10_000L else 4_000L)
        }
    }

    override fun onServiceConnected() {
        Almacen.iniciar(this)
        Avisos.canal(this)
        capa = Capa(this)
        Diagnostico.conectado = System.currentTimeMillis()
        instancia = this
        escucharPc()
        Diagnostico.mayorPausa = 0L
        Diagnostico.tic = 0L
        primerPlano()
        handler.post(tic)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tic)
        Diagnostico.conectado = 0L
        instancia = null
        Sincro.detener()
        enPrimerPlano = false
        Diagnostico.primerPlano = "no"
        if (::capa.isInitialized) capa.quitar()
        super.onDestroy()
    }

    override fun onInterrupt() {}

    fun escucharPc() {
        Sincro.iniciar(this) { msg ->
            val texto = Motor.aplicarRemoto(this, msg)
            if (texto != null) {
                android.widget.Toast.makeText(this, texto, android.widget.Toast.LENGTH_SHORT).show()
                evaluar()
            }
        }
    }

    /**
     * Sin esto, algunas marcas (Xiaomi/HyperOS) congelan el proceso mientras otra app está al frente
     * y los avisos de accesibilidad llegan todos juntos cuando vuelves a Umbral: demasiado tarde.
     */
    private fun primerPlano() {
        try {
            val n = Avisos.construir(this, Motor.activo(Almacen.actual))
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Avisos.ID_AVISO, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(Avisos.ID_AVISO, n)
            }
            enPrimerPlano = true
            Diagnostico.primerPlano = "sí"
        } catch (e: Throwable) {
            enPrimerPlano = false
            Diagnostico.primerPlano = "no (${e.javaClass.simpleName})"
            Diagnostico.error = "Primer plano: ${e.message}"
        }
    }

    override fun onAccessibilityEvent(ev: AccessibilityEvent?) {
        ev ?: return
        if (!::capa.isInitialized) return
        try {
            manejar(ev)
        } catch (e: Throwable) {
            Diagnostico.error = "${e.javaClass.simpleName}: ${e.message}"
        }
    }

    private fun manejar(ev: AccessibilityEvent) {
        val tipo = ev.eventType
        val t = SystemClock.uptimeMillis()
        val pkg = ev.packageName?.toString()
        Diagnostico.eventos++
        Diagnostico.ultimoEvento = "${nombreTipo(tipo)} · ${pkg ?: "—"}"
        Diagnostico.ultimoEventoT = System.currentTimeMillis()

        var delante: String? = null
        when (tipo) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> if (pkg != null) {
                if (pkg == packageName) {
                    // La capa también es de Umbral: solo cuentan las pantallas de la app.
                    if (ev.className?.toString().orEmpty().endsWith("Activity")) delante = pkg
                } else if (!ignorable(pkg)) {
                    delante = pkg
                }
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> Diagnostico.ventanaActiva = appDelante() ?: "—"
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // Algunas marcas (Xiaomi) no avisan el cambio de ventana al abrir una app desde el inicio:
                // si llegan cambios de contenido de otra app desde la ventana activa, esa app está al frente.
                if (pkg != null && pkg != paquete && pkg != packageName && t - ultimaMirada > 300) {
                    ultimaMirada = t
                    val activa = runCatching { rootInActiveWindow?.windowId }.getOrNull()
                    if (activa != null && ev.windowId == activa && !ignorable(pkg)) delante = pkg
                }
            }
        }

        if (delante != null && delante != paquete) {
            paquete = delante
            dominio = ""
            Diagnostico.anotarCambio(delante, nombreTipo(tipo))
            evaluar()
        } else if (tipo == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || tipo == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            evaluar()
        }

        if (paquete in NAVEGADORES && pkg == paquete) {
            if (tipo == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || t - ultimaLecturaWeb > 700) {
                ultimaLecturaWeb = t
                val d = leerDominio(paquete)
                if (d != null && d != dominio) {
                    dominio = d
                    evaluar()
                }
            }
        }
        Diagnostico.paquete = paquete
        Diagnostico.dominio = dominio
    }

    private fun nombreTipo(t: Int) = when (t) {
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "ventana"
        AccessibilityEvent.TYPE_WINDOWS_CHANGED -> "ventanas"
        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> "contenido"
        else -> "otro($t)"
    }

    /**
     * La app que está al frente de verdad: la ventana de aplicación activa.
     * La capa de bloqueo no cuenta (es una ventana de accesibilidad); Umbral sí, para no taparse a sí mismo.
     */
    private fun appDelante(): String? {
        val ventanas = runCatching { windows }.getOrNull().orEmpty()
        val apps = ventanas.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val w = apps.firstOrNull { it.isActive } ?: apps.firstOrNull { it.isFocused }
        Diagnostico.ventanas = "${ventanas.size} ventanas, ${apps.size} de apps"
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
        Diagnostico.bloqueo = b?.first ?: "—"
        if (b == null) {
            if (capa.visible) capa.quitar()
            return
        }
        val (clave, etiqueta, a) = b
        if (capa.clave == clave) return
        Motor.registrarBloqueo(a.modo.id, etiqueta)
        Diagnostico.ultimaCapa = "$etiqueta · ${java.text.DateFormat.getTimeInstance().format(java.util.Date())}"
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
        val vista = appDelante()
        Diagnostico.ventanaActiva = vista ?: "—"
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

/** Lo que ve el servicio, para la tarjeta de diagnóstico de Ajustes. */
object Diagnostico {
    @Volatile var conectado = 0L
    @Volatile var eventos = 0L
    @Volatile var ultimoEvento = "—"
    @Volatile var ultimoEventoT = 0L
    @Volatile var paquete = "—"
    @Volatile var dominio = ""
    @Volatile var ventanaActiva = "—"
    @Volatile var ventanas = "—"
    @Volatile var bloqueo = "—"
    @Volatile var ultimaCapa = "—"
    @Volatile var tic = 0L
    @Volatile var error = ""
    @Volatile var primerPlano = "—"
    /** La revisión corre cada 4–10 s; si Android congela a Umbral, aquí se ve un salto grande. */
    @Volatile var mayorPausa = 0L
    @Volatile var mayorPausaA = ""
    @Volatile var cambios: List<String> = emptyList()

    fun anotarCambio(paquete: String, por: String) {
        val hora = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
        cambios = (listOf("$hora ${paquete.substringAfterLast('.')} ($por)") + cambios).take(6)
    }
}
