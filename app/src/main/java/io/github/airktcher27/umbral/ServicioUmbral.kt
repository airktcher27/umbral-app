package io.github.airktcher27.umbral

import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast

/**
 * El corazón de Umbral en el celular, sin accesibilidad (así los bancos no lo bloquean):
 * - mira qué app está al frente con «Acceso a datos de uso» (cada 0,7 s),
 * - tapa lo bloqueado con «Mostrar sobre otras apps»,
 * - revisa horarios y pases, escucha al PC y corre en primer plano para que Xiaomi no lo congele.
 */
class ServicioUmbral : Service() {

    companion object {
        @Volatile var activo = false
        @Volatile private var instancia: ServicioUmbral? = null

        fun iniciar(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, ServicioUmbral::class.java)) }
                .onFailure { Diagnostico.error = "No se pudo iniciar el servicio: ${it.message}" }
        }

        /** Tras cambiar el código o activar la sincronización en Ajustes. */
        fun reiniciarSincro(ctx: Context) {
            val s = instancia
            if (s != null) s.escucharPc() else iniciar(ctx)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var desde = 0L

    private val mirar = object : Runnable {
        override fun run() {
            try {
                appDelante()?.let { Portero.alFrente(this@ServicioUmbral, it, "uso") }
            } catch (e: Throwable) {
                Diagnostico.error = "${e.javaClass.simpleName}: ${e.message}"
            }
            handler.postDelayed(this, 700L)
        }
    }

    private val tic = object : Runnable {
        override fun run() {
            try {
                Portero.revisarTiempo(this@ServicioUmbral)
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

    override fun onCreate() {
        super.onCreate()
        Almacen.iniciar(this)
        Avisos.canal(this)
        primerPlano()
        activo = true
        instancia = this
        Portero.servicio = this
        Diagnostico.conectado = System.currentTimeMillis()
        Diagnostico.mayorPausa = 0L
        Diagnostico.tic = 0L
        escucharPc()
        handler.post(mirar)
        handler.post(tic)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        primerPlano()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(mirar)
        handler.removeCallbacks(tic)
        activo = false
        instancia = null
        if (Portero.servicio === this) {
            Portero.quitarCapa()
            Portero.servicio = null
        }
        Sincro.detener()
        Diagnostico.conectado = 0L
        Diagnostico.primerPlano = "no"
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun primerPlano() {
        try {
            val n = Avisos.construir(this, Motor.activo(Almacen.actual))
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Avisos.ID_AVISO, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(Avisos.ID_AVISO, n)
            }
            Diagnostico.primerPlano = "sí"
        } catch (e: Throwable) {
            Diagnostico.primerPlano = "no (${e.javaClass.simpleName})"
            Diagnostico.error = "Primer plano: ${e.message}"
        }
    }

    fun escucharPc() {
        Sincro.iniciar(this) { msg ->
            val texto = Motor.aplicarRemoto(this, msg)
            if (texto != null) {
                Toast.makeText(this, texto, Toast.LENGTH_SHORT).show()
                Portero.evaluar(this)
            }
        }
    }

    /** La última app que pasó al frente según «datos de uso», o null si no cambió nada. */
    private fun appDelante(): String? {
        if (!Permisos.uso(this)) return null
        val usm = getSystemService(UsageStatsManager::class.java) ?: return null
        val ahora = System.currentTimeMillis()
        val inicio = if (desde == 0L) ahora - 60_000L else desde - 2_000L
        val eventos = usm.queryEvents(inicio, ahora)
        val ev = UsageEvents.Event()
        var ultimo: String? = null
        var ultimoT = 0L
        while (eventos.hasNextEvent()) {
            eventos.getNextEvent(ev)
            if (ev.eventType == 1 && ev.timeStamp >= ultimoT) { // 1 = ACTIVITY_RESUMED (antes MOVE_TO_FOREGROUND)
                ultimo = ev.packageName
                ultimoT = ev.timeStamp
            }
        }
        desde = ahora
        if (ultimo != null) {
            Diagnostico.eventos++
            Diagnostico.ultimoEvento = "uso · $ultimo"
            Diagnostico.ultimoEventoT = ahora
        }
        return ultimo
    }
}

/** Arranca Umbral al encender el celular y después de cada actualización. */
class Arranque : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Almacen.iniciar(ctx)
        ServicioUmbral.iniciar(ctx)
    }
}
