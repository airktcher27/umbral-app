package io.github.airktcher27.umbral

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

/** El modo que manda ahora. hasta = null es «sin límite». */
data class Activo(val modo: Modo, val manual: Boolean, val hasta: Long?)

data class Resumen(
    val minutos: Map<String, Long>,
    val bloqueos: Map<String, Int>,
    val pases: Int,
    val aTiempo: Int,
    val tarde: Int,
)

object Motor {
    private const val DIA = 24 * 60 * 60 * 1000L
    private const val GUARDAR_DIAS = 120L
    private var firma: String? = null

    fun ahora() = System.currentTimeMillis()

    private fun zdt(ms: Long): ZonedDateTime = ZonedDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
    private fun ms(z: ZonedDateTime) = z.toInstant().toEpochMilli()

    /** Inicio del día de `ms` desplazado `dias` días (negativo = hacia atrás). */
    fun inicioDia(ms: Long, dias: Long = 0): Long = ms(zdt(ms).truncatedTo(ChronoUnit.DAYS).plusDays(dias))

    fun activo(e: Estado, t: Long = ahora()): Activo? {
        e.manual?.let { m ->
            if (m.hasta == null || t < m.hasta) {
                e.modos.find { it.id == m.modoId }?.let { return Activo(it, true, m.hasta) }
            }
        }
        for (modo in e.modos) {
            val fin = finHorario(modo, t) ?: continue
            if ((e.saltar[modo.id] ?: 0L) > t) continue
            return Activo(modo, false, fin)
        }
        return null
    }

    /** Si `t` cae dentro de un horario del modo, cuándo termina ese bloque. */
    fun finHorario(modo: Modo, t: Long): Long? {
        val z = zdt(t)
        val hoy = z.truncatedTo(ChronoUnit.DAYS)
        val minuto = z.hour * 60 + z.minute
        val dia = z.dayOfWeek.value
        val ayer = if (dia == 1) 7 else dia - 1
        for (h in modo.horarios) {
            if (h.inicio < h.fin) {
                if (dia in h.dias && minuto >= h.inicio && minuto < h.fin) return ms(hoy.plusMinutes(h.fin.toLong()))
            } else if (h.inicio > h.fin) {
                if (dia in h.dias && minuto >= h.inicio) return ms(hoy.plusDays(1).plusMinutes(h.fin.toLong()))
                if (ayer in h.dias && minuto < h.fin) return ms(hoy.plusMinutes(h.fin.toLong()))
            }
        }
        return null
    }

    /** El siguiente horario que empieza (en los próximos 7 días). */
    fun proximo(e: Estado, t: Long = ahora()): Pair<Modo, Long>? {
        val hoy = zdt(t).truncatedTo(ChronoUnit.DAYS)
        var mejor: Pair<Modo, Long>? = null
        for (d in 0L..7L) {
            val dia = hoy.plusDays(d)
            for (modo in e.modos) for (h in modo.horarios) {
                if (dia.dayOfWeek.value !in h.dias) continue
                val inicio = ms(dia.plusMinutes(h.inicio.toLong()))
                if (inicio > t && (mejor == null || inicio < mejor.second)) mejor = modo to inicio
            }
            if (mejor != null) return mejor
        }
        return null
    }

    fun activar(ctx: Context, modoId: String, minutos: Int?) {
        val t = ahora()
        Almacen.cambiar { it.copy(manual = Manual(modoId, t, minutos?.let { m -> t + m * 60_000L }), saltar = it.saltar - modoId) }
        revisar(ctx, forzar = true)
    }

    /** Salir del modo activo (después del freno si bloquea). */
    fun salir(ctx: Context) {
        val t = ahora()
        val e = Almacen.actual
        val a = activo(e, t) ?: return
        Almacen.cambiar { s ->
            var saltar = s.saltar.filterValues { it > t }
            // Si el mismo modo también está en horario, se salta hasta que termine ese bloque.
            finHorario(a.modo, t)?.let { fin -> saltar = saltar + (a.modo.id to fin) }
            val eventos = if (a.modo.bloquea) s.eventos + Evento(t, "salida", a.modo.id) else s.eventos
            s.copy(manual = null, saltar = saltar, eventos = eventos)
        }
        revisar(ctx, forzar = true)
    }

    fun tienePase(e: Estado, clave: String, t: Long = ahora()) = e.pases.any { it.clave == clave && it.hasta > t }

    fun darPase(ctx: Context, clave: String, etiqueta: String) {
        val t = ahora()
        val e = Almacen.actual
        val hasta = t + e.ajustes.minutosPase * 60_000L
        val modo = activo(e, t)?.modo?.id ?: ""
        Almacen.cambiar { s ->
            s.copy(
                pases = s.pases.filter { it.clave != clave } + Pase(clave, etiqueta, hasta, t),
                eventos = s.eventos + Evento(t, "pase", modo, etiqueta, hasta),
            )
        }
        revisar(ctx)
    }

    fun cerrarPase(p: Pase, resultado: String) {
        Almacen.cambiar { s ->
            s.copy(
                pases = s.pases.filter { it != p },
                eventos = s.eventos.map { v -> if (v.tipo == "pase" && v.t == p.eventoT) v.copy(resultado = resultado) else v },
            )
        }
    }

    fun registrarBloqueo(modoId: String, etiqueta: String) {
        Almacen.cambiar { it.copy(eventos = it.eventos + Evento(ahora(), "bloqueo", modoId, etiqueta)) }
    }

    /**
     * Anota el cambio de modo en el registro (sesiones) y actualiza el aviso, el widget y el mosaico.
     * La llaman el servicio (cada pocos segundos) y la app al abrirse.
     */
    fun revisar(ctx: Context, forzar: Boolean = false) {
        val t = ahora()
        val e = Almacen.actual
        val a = activo(e, t)
        val id = a?.modo?.id
        val manualVencido = e.manual?.hasta?.let { it <= t } == true
        if (id != e.sesionModo || manualVencido) {
            Almacen.cambiar { s ->
                var eventos = s.eventos
                if (id != s.sesionModo && s.sesionModo != null && s.sesionDesde > 0) {
                    eventos = eventos + Evento(s.sesionDesde, "sesion", s.sesionModo, fin = t)
                }
                val limite = t - GUARDAR_DIAS * DIA
                s.copy(
                    eventos = eventos.filter { it.t >= limite },
                    sesionModo = if (id != s.sesionModo) id else s.sesionModo,
                    sesionDesde = if (id != s.sesionModo) (if (id != null) t else 0L) else s.sesionDesde,
                    manual = if (manualVencido) null else s.manual,
                    saltar = s.saltar.filterValues { it > t },
                )
            }
        }
        val nueva = "${a?.modo?.id}|${a?.modo?.nombre}|${a?.hasta}|${e.ajustes.estilo}|${e.ajustes.modoColor}|${e.modos.joinToString { it.nombre }}"
        if (forzar || nueva != firma) {
            firma = nueva
            Avisos.actualizar(ctx, a)
            WidgetUmbral.actualizar(ctx)
            TileUmbral.pedirActualizar(ctx)
        }
    }

    fun resumenDia(e: Estado, inicio: Long, fin: Long, t: Long = ahora()): Resumen {
        val acum = mutableMapOf<String, Long>()
        fun sumar(modo: String, a: Long, b: Long) {
            val s = max(a, inicio)
            val f = min(b, fin)
            if (f > s) acum[modo] = (acum[modo] ?: 0L) + (f - s)
        }
        e.eventos.filter { it.tipo == "sesion" }.forEach { sumar(it.modo, it.t, it.fin) }
        if (e.sesionModo != null && e.sesionDesde > 0) sumar(e.sesionModo, e.sesionDesde, t)
        val delDia = e.eventos.filter { it.t in inicio until fin }
        val pases = delDia.filter { it.tipo == "pase" }
        return Resumen(
            minutos = acum.mapValues { it.value / 60_000L }.filterValues { it > 0 },
            bloqueos = delDia.filter { it.tipo == "bloqueo" }.groupingBy { it.etiqueta }.eachCount(),
            pases = pases.size,
            aTiempo = pases.count { it.resultado == "a tiempo" },
            tarde = pases.count { it.resultado == "tarde" },
        )
    }

    fun nombreModo(e: Estado, id: String) = e.modos.find { it.id == id }?.nombre ?: id
}
