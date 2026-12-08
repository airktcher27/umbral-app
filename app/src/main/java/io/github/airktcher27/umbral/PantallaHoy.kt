package io.github.airktcher27.umbral

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

private val DURACIONES = listOf<Pair<String, Int?>>("30 min" to 30, "1 h" to 60, "2 h" to 120, "Sin límite" to null)

@Composable
fun PantallaHoy(e: Estado, ahora: Long, servicioOk: Boolean, pedirFreno: (PedidoFreno) -> Unit) {
    val ctx = LocalContext.current
    val a = Motor.activo(e, ahora)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Encabezado("Umbral", subtitulo = Tiempo.fechaLarga(ahora))
        Column(
            Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!servicioOk) TarjetaPermiso()
            if (servicioOk && !Bateria.sinRestricciones(LocalContext.current)) TarjetaBateria()
            TarjetaModo(e, a, ahora, pedirFreno)
            Motor.proximo(e, ahora)?.let { (modo, inicio) ->
                Tarjeta {
                    Etiqueta("Próximo horario")
                    Spacer(Modifier.height(6.dp))
                    val cuando = if (Motor.inicioDia(inicio) == Motor.inicioDia(ahora)) "hoy" else Tiempo.diaCorto(inicio)
                    Text("${modo.nombre} · $cuando a las ${Tiempo.hora(ctx, inicio)}", style = MaterialTheme.typography.titleMedium)
                }
            }
            TarjetaResumen(e, ahora)
        }
    }
}

@Composable
private fun TarjetaModo(e: Estado, a: Activo?, ahora: Long, pedirFreno: (PedidoFreno) -> Unit) {
    val l = look()
    val ctx = LocalContext.current
    val fondo = if (l.f.mayus) l.p.surface else l.p.accent
    val letra = if (l.f.mayus) l.p.ink else l.p.onAccent
    var duracion by rememberSaveable { mutableStateOf<Int?>(60) }

    fun cambiar(destino: Modo?) {
        val hacer = { if (destino == null) Motor.salir(ctx) else Motor.activar(ctx, destino.id, duracion) }
        if (a != null && a.modo.bloquea) {
            pedirFreno(
                PedidoFreno(
                    titulo = if (destino == null) "¿Salir de ${a.modo.nombre}?" else "¿Cambiar de ${a.modo.nombre} a ${destino.nombre}?",
                    texto = "Espera un momento. Si cuando termine todavía quieres, puedes hacerlo.",
                    confirmar = if (destino == null) "Salir" else "Cambiar",
                    accion = hacer,
                )
            )
        } else {
            hacer()
        }
    }

    Box {
        Tarjeta(
            modifier = if (l.f.tinta) Modifier.padding(top = 96.dp) else Modifier,
            color = fondo, contenido = letra,
        ) {
            if (a != null) {
                Etiqueta(if (a.modo.bloquea) "Modo activo · bloqueo" else "Modo activo", letra.copy(alpha = 0.75f))
                Text(a.modo.nombre, style = MaterialTheme.typography.displaySmall)
                val llevas = if (e.sesionModo == a.modo.id && e.sesionDesde > 0) (ahora - e.sesionDesde) / 60_000L else 0L
                Text(
                    buildString {
                        append("Llevas ${Tiempo.duracion(llevas)}")
                        append(" · ")
                        append(
                            when {
                                a.hasta == null -> "sin límite"
                                a.manual -> "hasta las ${Tiempo.hora(ctx, a.hasta)}"
                                else -> "por horario hasta las ${Tiempo.hora(ctx, a.hasta)}"
                            }
                        )
                    },
                    style = MaterialTheme.typography.bodyLarge, color = letra.copy(alpha = 0.85f),
                )
                val tarea = Motor.tareaActual(e, ahora)
                if (tarea.isNotBlank()) {
                    Text("Para: $tarea", style = MaterialTheme.typography.titleMedium, color = letra)
                }
                Spacer(Modifier.height(16.dp))
                val otros = e.modos.filter { it.id != a.modo.id }
                if (otros.isNotEmpty()) {
                    Etiqueta("Cambiar a", letra.copy(alpha = 0.75f))
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        otros.forEach { m -> Pildora(m.nombre, false, { cambiar(m) }, color = letra, sobre = fondo) }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Boton("Salir de ${a.modo.nombre}", { cambiar(null) }, Modifier.fillMaxWidth(), secundario = true, letra = letra)
            } else {
                Etiqueta("Sin modo activo", letra.copy(alpha = 0.75f))
                Text("¿Qué toca ahora?", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DURACIONES.forEach { (texto, min) -> Pildora(texto, duracion == min, { duracion = min }, color = letra, sobre = fondo) }
                }
                Spacer(Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    e.modos.forEach { m ->
                        Boton("Empezar ${m.nombre}", { cambiar(m) }, Modifier.fillMaxWidth(), fondo = letra, letra = fondo)
                    }
                }
            }
        }
        if (l.f.tinta) {
            Image(
                painterResource(R.drawable.gato), contentDescription = null,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 18.dp).size(width = 136.dp, height = 118.dp),
            )
        }
    }
}

@Composable
private fun TarjetaPermiso() {
    val l = look()
    val ctx = LocalContext.current
    Tarjeta(color = l.p.accentSoft) {
        Etiqueta("Falta un paso")
        Text("Activa el bloqueo", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            "Umbral usa el servicio de accesibilidad de Android para saber qué app tienes abierta y leer la barra de direcciones de los navegadores. No lee lo que escribes ni envía nada a internet.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "1. Como Umbral no viene de Play Store, Android esconde el permiso. Abre la info de la app, toca ⋮ (arriba a la derecha) y luego «Permitir configuración restringida». Si no aparece, sigue al paso 2.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        Boton("Abrir info de la app", {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        }, Modifier.fillMaxWidth(), secundario = true)
        Spacer(Modifier.height(14.dp))
        Text(
            "2. En Accesibilidad → Apps instaladas (o Servicios descargados) → Umbral · bloqueo, actívalo.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        Boton("Abrir Accesibilidad", { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun TarjetaBateria() {
    val l = look()
    val ctx = LocalContext.current
    Tarjeta(color = l.p.accentSoft) {
        Etiqueta("Falta un paso")
        Text("Quita las restricciones de batería", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            "Si no, el sistema pausa a Umbral mientras usas otra app y el bloqueo llega tarde. En Xiaomi: elige «Sin restricciones». Revisa también que «Inicio automático» esté activado.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))
        Boton("Quitar restricciones", { Bateria.pedir(ctx) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Boton("Abrir info de la app", {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        }, Modifier.fillMaxWidth(), secundario = true)
    }
}

@Composable
private fun TarjetaResumen(e: Estado, ahora: Long) {
    val l = look()
    val r = Motor.resumenDia(e, Motor.inicioDia(ahora), Motor.inicioDia(ahora, 1), ahora)
    Tarjeta {
        Etiqueta("Hoy")
        Spacer(Modifier.height(8.dp))
        if (r.minutos.isEmpty() && r.bloqueos.isEmpty() && r.pases == 0) {
            Text("Todavía nada. Cuando uses un modo, aquí verás cuánto tiempo llevas.", color = l.p.muted)
        }
        r.minutos.forEach { (modo, min) -> Fila(Motor.nombreModo(e, modo), Tiempo.duracion(min)) }
        if (r.bloqueos.isNotEmpty()) {
            if (r.minutos.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = l.p.line)
            Fila("Intentos bloqueados", r.bloqueos.values.sum().toString())
            Text(
                r.bloqueos.entries.sortedByDescending { it.value }.joinToString(" · ") { "${it.key} ×${it.value}" },
                style = MaterialTheme.typography.bodySmall, color = l.p.muted,
            )
        }
        if (r.pases > 0) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = l.p.line)
            Fila("Pases", r.pases.toString())
            Text(
                "${r.aTiempo} a tiempo · ${r.tarde} tarde" + if (r.pases - r.aTiempo - r.tarde > 0) " · ${r.pases - r.aTiempo - r.tarde} en curso" else "",
                style = MaterialTheme.typography.bodySmall, color = l.p.muted,
            )
        }
    }
}

@Composable
fun Fila(izquierda: String, derecha: String) {
    val l = look()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(izquierda, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(derecha, style = MaterialTheme.typography.titleMedium.copy(fontFamily = l.f.numeros))
    }
}
