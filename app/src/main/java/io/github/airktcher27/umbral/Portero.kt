package io.github.airktcher27.umbral

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.WindowManager

/** Permisos que Umbral necesita (sin accesibilidad, para que los bancos no lo bloqueen). */
object Permisos {
    /** «Acceso a datos de uso»: saber qué app está al frente. */
    fun uso(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val modo = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        return modo == AppOpsManager.MODE_ALLOWED
    }

    /** «Mostrar sobre otras apps»: poner la pantalla de bloqueo encima. */
    fun superponer(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    /** Opcional: el servicio de accesibilidad, solo para leer la dirección en los navegadores. */
    fun accesibilidad(ctx: Context): Boolean {
        val lista = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val yo = ComponentName(ctx, ServicioBloqueo::class.java)
        return lista.split(':').any { ComponentName.unflattenFromString(it) == yo }
    }

    fun listo(ctx: Context) = uso(ctx) && superponer(ctx)

    fun abrirUso(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun abrirSuperponer(ctx: Context) {
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/**
 * El portero: sabe qué app está al frente (por «datos de uso» o, si está activo, por accesibilidad)
 * y qué dominio muestra el navegador (solo con accesibilidad), y tapa lo bloqueado.
 */
object Portero {
    @Volatile var paquete = ""
        private set
    @Volatile var dominio = ""
        private set

    /** El servicio en primer plano (dibuja la capa con «Mostrar sobre otras apps»). */
    var servicio: Context? = null
    /** El servicio de accesibilidad, si está activo (opcional, para sitios). */
    var accesibilidad: AccessibilityService? = null

    private var capa: Capa? = null
    private var capaDe: Any? = null

    /** La capa con la mejor vía disponible ahora mismo. */
    private fun capa(): Capa? {
        val s = servicio
        val a = accesibilidad
        val (ctx, tipo) = when {
            s != null && Settings.canDrawOverlays(s) -> s to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            a != null -> a to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            else -> return null
        }
        if (capaDe !== ctx) {
            capa?.quitar()
            capa = Capa(ctx, tipo)
            capaDe = ctx
        }
        return capa
    }

    fun quitarCapa() {
        capa?.quitar()
    }

    fun ignorable(ctx: Context, pkg: String): Boolean {
        if (pkg == "com.android.systemui" || pkg == "android") return true
        val teclado = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: return false
        return teclado.startsWith("$pkg/")
    }

    fun alFrente(ctx: Context, pkg: String, por: String) {
        if (pkg.isEmpty() || ignorable(ctx, pkg)) return
        if (pkg != paquete) {
            paquete = pkg
            dominio = ""
            Diagnostico.paquete = pkg
            Diagnostico.dominio = ""
            Diagnostico.anotarCambio(pkg, por)
        }
        evaluar(ctx)
    }

    fun alDominio(ctx: Context, d: String) {
        if (d == dominio) return
        dominio = d
        Diagnostico.dominio = d
        evaluar(ctx)
    }

    /** Qué hay que tapar ahora mismo, o null si nada. */
    private fun bloqueoActual(ctx: Context): Triple<String, String, Activo>? {
        val e = Almacen.actual
        val t = Motor.ahora()
        val a = Motor.activo(e, t) ?: return null
        if (!a.modo.bloquea || paquete.isEmpty() || paquete == ctx.packageName) return null
        if (paquete in a.modo.apps) {
            val clave = "app:$paquete"
            return if (Motor.tienePase(e, clave, t)) null else Triple(clave, Apps.etiqueta(ctx, paquete), a)
        }
        if (dominio.isNotEmpty()) {
            val sitio = a.modo.sitios.firstOrNull { Web.coincide(dominio, it) } ?: return null
            val clave = "web:$sitio"
            return if (Motor.tienePase(e, clave, t)) null else Triple(clave, sitio, a)
        }
        return null
    }

    fun evaluar(ctx: Context) {
        val b = bloqueoActual(ctx)
        Diagnostico.bloqueo = b?.first ?: "—"
        val c = capa()
        if (b == null) {
            if (c?.visible == true) c.quitar()
            return
        }
        if (c == null) {
            Diagnostico.error = "Sin permiso para mostrar la pantalla de bloqueo"
            return
        }
        val (clave, etiqueta, a) = b
        if (c.clave == clave && c.visible) return
        Motor.registrarBloqueo(a.modo.id, etiqueta)
        Diagnostico.ultimaCapa = "$etiqueta · ${java.text.DateFormat.getTimeInstance().format(java.util.Date())}"
        c.mostrar(
            clave, etiqueta,
            onVolver = {
                c.quitar()
                irAlInicio(ctx)
            },
            onPase = {
                Motor.darPase(ctx, clave, etiqueta)
                c.quitar()
            },
            onSalir = {
                Motor.salir(ctx)
                c.quitar()
            },
        )
    }

    private fun irAlInicio(ctx: Context) {
        val a = accesibilidad
        if (a != null) {
            a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            return
        }
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Cada pocos segundos: horarios, pases vencidos y volver a mirar. */
    fun revisarTiempo(ctx: Context) {
        Motor.revisar(ctx)
        val t = Motor.ahora()
        for (p in Almacen.actual.pases.filter { it.hasta <= t }) {
            val enUso = when {
                p.clave.startsWith("web:") -> dominio.isNotEmpty() && Web.coincide(dominio, p.clave.removePrefix("web:"))
                else -> p.clave == "app:$paquete"
            }
            Motor.cerrarPase(p, if (enUso) "tarde" else "a tiempo")
        }
        evaluar(ctx)
    }
}

/** Lo que ve Umbral, para la tarjeta de diagnóstico de Ajustes. */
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
    @Volatile var mayorPausa = 0L
    @Volatile var mayorPausaA = ""
    @Volatile var cambios: List<String> = emptyList()

    fun anotarCambio(paquete: String, por: String) {
        val hora = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
        cambios = (listOf("$hora ${paquete.substringAfterLast('.')} ($por)") + cambios).take(6)
    }
}
