package io.github.airktcher27.umbral

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Un bloque de horario. dias: 1 = lunes … 7 = domingo. inicio y fin en minutos del día; si fin < inicio, termina al día siguiente. */
data class Horario(val dias: Set<Int>, val inicio: Int, val fin: Int)

data class Modo(
    val id: String,
    val nombre: String,
    val bloquea: Boolean,
    val apps: Set<String>,
    val sitios: List<String>,
    val horarios: List<Horario>,
)

/** Un modo activado a mano. hasta = null es «sin límite». */
data class Manual(val modoId: String, val desde: Long, val hasta: Long?)

/** «Solo N minutos» a una app (clave "app:paquete") o a un sitio ("web:dominio"). */
data class Pase(val clave: String, val etiqueta: String, val hasta: Long, val eventoT: Long)

/**
 * Registro. tipos: sesion (t → fin en un modo), bloqueo, pase (resultado: "", "a tiempo" o "tarde"),
 * salida (saliste antes de tiempo con el freno).
 */
data class Evento(
    val t: Long,
    val tipo: String,
    val modo: String,
    val etiqueta: String = "",
    val fin: Long = 0L,
    val resultado: String = "",
)

data class Ajustes(
    val estilo: String = "sereno",
    val modoColor: String = "auto",
    val espera: Int = 60,
    val minutosPase: Int = 5,
)

data class Estado(
    val modos: List<Modo>,
    val manual: Manual? = null,
    /** Horarios saltados con el freno: id de modo → hasta cuándo. */
    val saltar: Map<String, Long> = emptyMap(),
    val pases: List<Pase> = emptyList(),
    val eventos: List<Evento> = emptyList(),
    val ajustes: Ajustes = Ajustes(),
    val sesionModo: String? = null,
    val sesionDesde: Long = 0L,
)

object Almacen {
    // Va primero: _estado la usa al crearse y Kotlin inicializa en orden de declaración.
    private val DISTRACTORAS = listOf(
        "com.instagram.android", "com.instagram.barcelona", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.google.android.youtube", "com.twitter.android", "com.facebook.katana", "com.reddit.frontpage",
        "com.netflix.mediaclient", "com.snapchat.android", "tv.twitch.android.app", "com.pinterest",
    )

    private var prefs: SharedPreferences? = null
    private val _estado = MutableStateFlow(Estado(modos = modosIniciales(emptySet())))
    val estado: StateFlow<Estado> = _estado
    val actual: Estado get() = _estado.value

    @Synchronized
    fun iniciar(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("umbral", Context.MODE_PRIVATE)
        prefs = p
        val texto = p.getString("estado", null)
        _estado.value = texto?.let { runCatching { estadoDe(JSONObject(it)) }.getOrNull() }
            ?: Estado(modos = modosIniciales(Apps.instaladasSet(ctx)))
    }

    @Synchronized
    fun cambiar(f: (Estado) -> Estado) {
        val nuevo = f(_estado.value)
        _estado.value = nuevo
        prefs?.edit()?.putString("estado", aJson(nuevo).toString())?.apply()
    }

    fun modosIniciales(instaladas: Set<String>) = listOf(
        Modo(
            id = "estudio", nombre = "Estudio", bloquea = true,
            apps = DISTRACTORAS.filter { it in instaladas }.toSet(),
            sitios = listOf("youtube.com", "instagram.com", "tiktok.com", "x.com", "twitter.com", "reddit.com", "facebook.com", "twitch.tv"),
            horarios = emptyList(),
        ),
        Modo(id = "juego", nombre = "Juego", bloquea = false, apps = emptySet(), sitios = emptyList(), horarios = emptyList()),
    )

    fun nuevoId() = "m" + System.currentTimeMillis().toString(36)

    // ---------- JSON ----------
    private fun JSONArray.cadenas() = (0 until length()).map { getString(it) }
    private fun JSONArray.objetos() = (0 until length()).map { getJSONObject(it) }

    private fun aJson(e: Estado): JSONObject = JSONObject().apply {
        put("version", 1)
        put("modos", JSONArray(e.modos.map { m ->
            JSONObject()
                .put("id", m.id).put("nombre", m.nombre).put("bloquea", m.bloquea)
                .put("apps", JSONArray(m.apps.toList()))
                .put("sitios", JSONArray(m.sitios))
                .put("horarios", JSONArray(m.horarios.map { h ->
                    JSONObject().put("dias", JSONArray(h.dias.sorted())).put("inicio", h.inicio).put("fin", h.fin)
                }))
        }))
        e.manual?.let { m ->
            put("manual", JSONObject().put("modo", m.modoId).put("desde", m.desde).apply { m.hasta?.let { put("hasta", it) } })
        }
        put("saltar", JSONObject().apply { e.saltar.forEach { (k, v) -> put(k, v) } })
        put("pases", JSONArray(e.pases.map { p ->
            JSONObject().put("clave", p.clave).put("etiqueta", p.etiqueta).put("hasta", p.hasta).put("evento", p.eventoT)
        }))
        put("eventos", JSONArray(e.eventos.map { v ->
            JSONObject().put("t", v.t).put("tipo", v.tipo).put("modo", v.modo).apply {
                if (v.etiqueta.isNotEmpty()) put("etiqueta", v.etiqueta)
                if (v.fin != 0L) put("fin", v.fin)
                if (v.resultado.isNotEmpty()) put("resultado", v.resultado)
            }
        }))
        put("ajustes", JSONObject()
            .put("estilo", e.ajustes.estilo).put("modoColor", e.ajustes.modoColor)
            .put("espera", e.ajustes.espera).put("minutosPase", e.ajustes.minutosPase))
        e.sesionModo?.let { put("sesionModo", it) }
        put("sesionDesde", e.sesionDesde)
    }

    private fun estadoDe(o: JSONObject): Estado {
        val modos = o.getJSONArray("modos").objetos().map { m ->
            Modo(
                id = m.getString("id"),
                nombre = m.getString("nombre"),
                bloquea = m.optBoolean("bloquea", true),
                apps = m.optJSONArray("apps")?.cadenas()?.toSet() ?: emptySet(),
                sitios = m.optJSONArray("sitios")?.cadenas() ?: emptyList(),
                horarios = m.optJSONArray("horarios")?.objetos()?.map { h ->
                    val d = h.getJSONArray("dias")
                    Horario((0 until d.length()).map { d.getInt(it) }.toSet(), h.getInt("inicio"), h.getInt("fin"))
                } ?: emptyList(),
            )
        }
        val manual = o.optJSONObject("manual")?.let { m ->
            Manual(m.getString("modo"), m.getLong("desde"), if (m.has("hasta")) m.getLong("hasta") else null)
        }
        val saltar = o.optJSONObject("saltar")?.let { s -> s.keys().asSequence().associateWith { s.getLong(it) } } ?: emptyMap()
        val pases = o.optJSONArray("pases")?.objetos()?.map { p ->
            Pase(p.getString("clave"), p.optString("etiqueta"), p.getLong("hasta"), p.optLong("evento"))
        } ?: emptyList()
        val eventos = o.optJSONArray("eventos")?.objetos()?.map { v ->
            Evento(v.getLong("t"), v.getString("tipo"), v.optString("modo"), v.optString("etiqueta"), v.optLong("fin"), v.optString("resultado"))
        } ?: emptyList()
        val a = o.optJSONObject("ajustes")
        val ajustes = if (a == null) Ajustes() else Ajustes(
            estilo = a.optString("estilo", "sereno"),
            modoColor = a.optString("modoColor", "auto"),
            espera = a.optInt("espera", 60),
            minutosPase = a.optInt("minutosPase", 5),
        )
        return Estado(
            modos = modos, manual = manual, saltar = saltar, pases = pases, eventos = eventos, ajustes = ajustes,
            sesionModo = if (o.has("sesionModo")) o.getString("sesionModo") else null,
            sesionDesde = o.optLong("sesionDesde"),
        )
    }
}
