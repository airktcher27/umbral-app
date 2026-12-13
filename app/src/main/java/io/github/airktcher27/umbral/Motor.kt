package io.github.airktcher27.umbral

import android.content.Context
import org.json.JSONObject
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

    fun activar(
        ctx: Context, modoId: String, minutos: Int?, publicar: Boolean = true,
        desde: Long? = null, hastaFijo: Long? = null, tarea: String = "",
    ) {
        val t = ahora()
        val inicio = desde ?: t
        val hasta = hastaFijo ?: minutos?.let { m -> t + m * 60_000L }
        Almacen.cambiar {
            it.copy(
                manual = Manual(modoId, inicio, hasta, tarea),
                saltar = it.saltar - modoId,
                eventos = if (tarea.isNotBlank()) it.eventos + Evento(t, "tarea", modoId, tarea) else it.eventos,
            )
        }
        revisar(ctx, forzar = true)
        if (publicar) {
            Sincro.publicar(ctx, JSONObject().put("tipo", "activar").put("modo", modoId).put("desde", inicio)
                .put("hasta", hasta ?: JSONObject.NULL).put("tarea", tarea))
        }
    }

    fun tareaActual(e: Estado, t: Long = ahora()): String {
        val a = activo(e, t) ?: return ""
        return if (a.manual) e.manual?.tarea.orEmpty() else ""
    }

    private var firmaResumen: String? = null
    private var ultimoResumen = 0L

    /**
     * Resumen para la tarjeta de Inicio. Solo si cambió; como mucho cada 10 min (salvo cambio de modo)
     * y al menos cada 3 h para que ntfy (que guarda ~12 h) siempre tenga uno.
     */
    fun publicarResumen(ctx: Context, urgente: Boolean = false) {
        val e = Almacen.actual
        val a = e.ajustes
        if (!a.sincro || a.tema.isBlank() || a.clave.isBlank()) return
        val t = ahora()
        val ini = inicioDia(t)
        val corte = if (e.sesionModo != null && e.sesionDesde > 0) e.sesionDesde else t
        val r = resumenDia(e, ini, inicioDia(t, 1), corte)
        val act = activo(e, t)
        val msg = JSONObject()
            .put("tipo", "resumen").put("equipo", "Celular")
            .put("dia", java.time.LocalDate.now().toString())
            .put("minutos", JSONObject(r.minutos as Map<*, *>))
            .put("bloqueos", JSONObject(r.bloqueos as Map<*, *>))
            .put("pases", r.pases).put("aTiempo", r.aTiempo).put("tarde", r.tarde)
            .put("sesion", if (e.sesionModo != null && e.sesionDesde > 0)
                JSONObject().put("modo", e.sesionModo).put("desde", maxOf(e.sesionDesde, ini)) else JSONObject.NULL)
            .put("activo", if (act != null) JSONObject().put("modo", act.modo.id)
                .put("hasta", act.hasta ?: JSONObject.NULL).put("tarea", tareaActual(e, t)) else JSONObject.NULL)
            .put("nombres", JSONObject(e.modos.associate { it.id to it.nombre } as Map<*, *>))
        val firma = msg.toString()
        val transcurrido = t - ultimoResumen
        if (firma == firmaResumen && transcurrido < 3 * 3_600_000L) return
        if (!urgente && transcurrido < 600_000L) return
        firmaResumen = firma
        ultimoResumen = t
        Sincro.publicar(ctx, msg)
    }

    /** Salir del modo activo (después del freno si bloquea). */
    fun salir(ctx: Context, publicar: Boolean = true) {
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
        if (publicar) Sincro.publicar(ctx, JSONObject().put("tipo", "salir").put("modo", a.modo.id))
    }

    /** Aplica un mensaje del PC. Devuelve un texto para avisar, o null si no cambió nada. */
    fun aplicarRemoto(ctx: Context, msg: JSONObject): String? {
        if (msg.optString("de") == Sincro.dispositivo(ctx)) return null
        val e = Almacen.actual
        val modo = e.modos.find { it.id == msg.optString("modo") } ?: return null
        when (msg.optString("tipo")) {
            "activar" -> {
                val hasta = if (msg.isNull("hasta")) null else msg.optLong("hasta")
                if (hasta != null && hasta <= ahora()) return null
                val a = activo(e)
                if (a != null && a.modo.id == modo.id && a.manual && a.hasta == hasta) return null
                val desde = msg.optLong("desde", ahora()).takeIf { it > 0 }
                val tarea = msg.optString("tarea")
                activar(ctx, modo.id, null, publicar = false, desde = desde, hastaFijo = hasta, tarea = tarea)
                return if (tarea.isNotBlank()) "${modo.nombre} activado para «$tarea»" else "${modo.nombre} activado desde el otro equipo"
            }
            "salir" -> {
                val a = activo(e) ?: return null
                if (a.modo.id != modo.id) return null
                salir(ctx, publicar = false)
                return "Saliste de ${modo.nombre} en el otro equipo"
            }
        }
        return null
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
        val nueva = "${a?.modo?.id}|${a?.modo?.nombre}|${a?.hasta}|${e.ajustes.estilo}|${e.ajustes.tono}|${e.ajustes.modoColor}|${e.modos.joinToString { it.nombre }}"
        val cambioModo = nueva.substringBefore('|') != firma?.substringBefore('|')
        if (forzar || nueva != firma) {
            firma = nueva
            Avisos.actualizar(ctx, a)
            WidgetUmbral.actualizar(ctx)
            TileUmbral.pedirActualizar(ctx)
        }
        publicarResumen(ctx, urgente = cambioModo)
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
