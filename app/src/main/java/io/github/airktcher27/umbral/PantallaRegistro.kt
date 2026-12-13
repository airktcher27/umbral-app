package io.github.airktcher27.umbral

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat

@Composable
fun PantallaRegistro(e: Estado, ahora: Long) {
    val l = look()
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Encabezado("Registro", subtitulo = "Últimos 7 días")
        Column(
            Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            var alguno = false
            for (d in 0L..6L) {
                val inicio = Motor.inicioDia(ahora, -d)
                val fin = Motor.inicioDia(ahora, -d + 1)
                val r = Motor.resumenDia(e, inicio, fin, ahora)
                val lineas = mutableListOf<Pair<Long, String>>()
                e.eventos.filter { it.t in inicio until fin }.forEach { v ->
                    val hora = Tiempo.hora(ctx, v.t)
                    when (v.tipo) {
                        "sesion" -> lineas += v.t to "$hora–${Tiempo.hora(ctx, v.fin)} · ${Motor.nombreModo(e, v.modo)} (${Tiempo.duracion((v.fin - v.t) / 60_000L)})"
                        "pase" -> {
                            val estado = when (v.resultado) { "a tiempo" -> "volviste a tiempo"; "tarde" -> "Umbral lo cerró"; else -> "en curso" }
                            lineas += v.t to "$hora · ${(v.fin - v.t) / 60_000L} min en ${v.etiqueta} · $estado"
                        }
                        "salida" -> lineas += v.t to "$hora · Saliste de ${Motor.nombreModo(e, v.modo)} antes de tiempo"
                        "tarea" -> lineas += v.t to "$hora · ${Motor.nombreModo(e, v.modo)} para «${v.etiqueta}»"
                    }
                }
                if (r.minutos.isEmpty() && r.bloqueos.isEmpty() && lineas.isEmpty()) continue
                alguno = true
                Tarjeta {
                    Etiqueta(if (d == 0L) "Hoy" else if (d == 1L) "Ayer" else Tiempo.diaCorto(inicio))
                    Spacer(Modifier.height(6.dp))
                    r.minutos.forEach { (modo, min) -> Fila(Motor.nombreModo(e, modo), Tiempo.duracion(min)) }
                    if (r.bloqueos.isNotEmpty()) {
                        Fila("Intentos bloqueados", r.bloqueos.values.sum().toString())
                        Text(
                            r.bloqueos.entries.sortedByDescending { it.value }.joinToString(" · ") { "${it.key} ×${it.value}" },
                            style = MaterialTheme.typography.bodySmall, color = l.p.muted,
                        )
                    }
                    if (lineas.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = l.p.line)
                        lineas.sortedByDescending { it.first }.forEach { (_, texto) ->
                            Text(texto, Modifier.padding(vertical = 3.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (!alguno) {
                Tarjeta { Text("Todavía no hay registro. Empieza un modo desde Hoy.", color = l.p.muted) }
            }
        }
    }
}

@Composable
fun PantallaAjustes(e: Estado, ahora: Long, servicioOk: Boolean) {
    val l = look()
    val ctx = LocalContext.current
    val a = Motor.activo(e, ahora)
    val trabado = a?.modo?.bloquea == true
    val oscuroSistema = androidx.compose.foundation.isSystemInDarkTheme()

    fun cambiarFreno(f: (Ajustes) -> Ajustes) {
        if (trabado) {
            Toast.makeText(ctx, "No se puede cambiar con ${a?.modo?.nombre} activo", Toast.LENGTH_SHORT).show()
        } else {
            Almacen.cambiar { it.copy(ajustes = f(it.ajustes)) }
        }
    }
    fun cambiarAspecto(f: (Ajustes) -> Ajustes) {
        Almacen.cambiar { it.copy(ajustes = f(it.ajustes)) }
        Motor.revisar(ctx, forzar = true)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Encabezado("Ajustes")
        Column(
            Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Tarjeta {
                Etiqueta("Apariencia")
                Spacer(Modifier.height(10.dp))
                Text("Estilo", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                val modoEf = Apariencia.modoEfectivo(e.ajustes, oscuroSistema)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Apariencia.ESTILOS.forEach { (id, nombre) ->
                        val pal = Apariencia.paleta(id, modoEf, e.ajustes.tono)
                        val sel = e.ajustes.estilo == id
                        Surface(
                            onClick = { cambiarAspecto { it.copy(estilo = id) } },
                            shape = RoundedCornerShape(16.dp), color = pal.bg,
                            border = BorderStroke(if (sel) 2.5.dp else 1.dp, if (sel) l.p.ink else l.p.line),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(pal.accent, pal.surface2, pal.ink).forEach { col ->
                                        Box(Modifier.size(16.dp).background(col, CircleShape))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(nombre, style = MaterialTheme.typography.labelLarge, color = pal.ink)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Modo", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Apariencia.MODOS.forEach { (id, nombre) ->
                        Pildora(nombre, e.ajustes.modoColor == id, { cambiarAspecto { it.copy(modoColor = id) } })
                    }
                }
                if (e.ajustes.estilo == "sobrio") {
                    Spacer(Modifier.height(14.dp))
                    Text("Tono", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Apariencia.TONOS.forEach { (id, nombre) ->
                            val sel = e.ajustes.tono == id
                            Surface(
                                onClick = { cambiarAspecto { it.copy(tono = id) } },
                                modifier = Modifier.size(36.dp).semantics { contentDescription = "Tono $nombre" },
                                shape = CircleShape,
                                color = Apariencia.paleta("sobrio", modoEf, id).accent,
                                border = BorderStroke(if (sel) 3.dp else 1.dp, if (sel) l.p.ink else l.p.line),
                            ) {}
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        Apariencia.TONOS[e.ajustes.tono] ?: Apariencia.TONOS.getValue(Sobrio.TONO_POR_DEFECTO),
                        style = MaterialTheme.typography.bodySmall, color = l.p.muted,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("Movimiento", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Movimiento.OPCIONES.forEach { (id, nombre) ->
                        Pildora(nombre, e.ajustes.movimiento == id, { cambiarAspecto { it.copy(movimiento = id) } })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Suave deja solo fundidos cortos. Apagado quita todo el movimiento de Umbral en este celular.",
                    style = MaterialTheme.typography.bodySmall, color = l.p.muted,
                )
            }

            Tarjeta {
                Etiqueta("Freno")
                Spacer(Modifier.height(10.dp))
                Text("Espera antes de salir de un modo o abrir algo bloqueado", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30 to "30 s", 60 to "1 min", 120 to "2 min").forEach { (s, t) ->
                        Pildora(t, e.ajustes.espera == s, { cambiarFreno { it.copy(espera = s) } })
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Duración de «solo unos minutos»", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 5, 10).forEach { m ->
                        Pildora("$m min", e.ajustes.minutosPase == m, { cambiarFreno { it.copy(minutosPase = m) } })
                    }
                }
                if (trabado) {
                    Spacer(Modifier.height(10.dp))
                    Text("Con un modo de bloqueo activo, el freno no se puede cambiar.", style = MaterialTheme.typography.bodySmall, color = l.p.alert)
                }
            }

            Tarjeta {
                Etiqueta("Permisos")
                Spacer(Modifier.height(6.dp))
                Fila("Acceso a datos de uso", if (Permisos.uso(ctx)) "Sí" else "No")
                Fila("Mostrar sobre otras apps", if (Permisos.superponer(ctx)) "Sí" else "No")
                Boton("Datos de uso", { Permisos.abrirUso(ctx) }, Modifier.fillMaxWidth().padding(top = 6.dp), secundario = true)
                Boton("Mostrar encima", { Permisos.abrirSuperponer(ctx) }, Modifier.fillMaxWidth().padding(top = 6.dp), secundario = true)
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = l.p.line)
                Fila("Batería", if (Bateria.sinRestricciones(ctx)) "Sin restricciones" else "Con restricciones")
                Boton("Quitar restricciones de batería", { Bateria.pedir(ctx) }, Modifier.fillMaxWidth().padding(top = 6.dp), secundario = true)
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = l.p.line)
                Fila("Avisos", if (NotificationManagerCompat.from(ctx).areNotificationsEnabled()) "Activos" else "Apagados")
                Boton(
                    "Abrir info de la app", {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                    },
                    Modifier.fillMaxWidth().padding(top = 6.dp), secundario = true,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "En Xiaomi, para que «Volver a lo mío» te lleve al inicio: Info de la app → Otros permisos → «Mostrar ventanas emergentes mientras se ejecuta en segundo plano». Quitar estos permisos desactiva Umbral; la app no lo impide: es un acuerdo contigo mismo.",
                    style = MaterialTheme.typography.bodySmall, color = l.p.muted,
                )
            }

            Tarjeta {
                Etiqueta("Opcional · sitios en el navegador")
                Spacer(Modifier.height(6.dp))
                Fila("Servicio de accesibilidad", if (Permisos.accesibilidad(ctx)) "Activo" else "Apagado")
                Text(
                    "Solo hace falta para bloquear sitios (YouTube, Instagram…) abiertos en el navegador del celular: lee la barra de direcciones. Mientras esté activo, apps de bancos como Nu se niegan a abrir. Las apps se bloquean igual sin él.",
                    style = MaterialTheme.typography.bodySmall, color = l.p.muted,
                )
                Boton(
                    "Abrir Accesibilidad", { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    Modifier.fillMaxWidth().padding(top = 6.dp), secundario = true,
                )
            }

            TarjetaSincro(e)

            TarjetaDiagnostico(e)

            Tarjeta {
                Etiqueta("Acerca de")
                Spacer(Modifier.height(6.dp))
                val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Umbral $version", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Fase 2: celular y PC sincronizados. Lo que sigue: la conexión con Semestre e Inicio.",
                    style = MaterialTheme.typography.bodySmall, color = l.p.muted,
                )
            }
        }
    }
}

@Composable
private fun TarjetaDiagnostico(e: Estado) {
    val l = look()
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            ahora = System.currentTimeMillis()
        }
    }
    fun hace(t: Long) = if (t == 0L) "nunca" else "hace ${(ahora - t) / 1000} s"
    val d = Diagnostico
    val a = Motor.activo(e, ahora)
    Tarjeta {
        Etiqueta("Diagnóstico")
        Spacer(Modifier.height(6.dp))
        Text("Lo que ve Umbral, en vivo. Sirve para encontrar fallos.", style = MaterialTheme.typography.bodySmall, color = l.p.muted)
        Spacer(Modifier.height(8.dp))
        val lineas = listOf(
            "Servicio" to (if (d.conectado == 0L) "no conectado" else "conectado ${hace(d.conectado)}"),
            "Datos de uso / encima" to "${if (Permisos.uso(LocalContext.current)) "sí" else "no"} / ${if (Permisos.superponer(LocalContext.current)) "sí" else "no"}",
            "Accesibilidad (sitios)" to (if (Permisos.accesibilidad(LocalContext.current)) "activa" else "apagada"),
            "Primer plano" to d.primerPlano,
            "Batería" to (if (Bateria.sinRestricciones(LocalContext.current)) "sin restricciones" else "con restricciones"),
            "Mayor pausa entre revisiones" to (if (d.mayorPausa == 0L) "—" else "${d.mayorPausa} s (a las ${d.mayorPausaA})"),
            "Revisión periódica" to hace(d.tic),
            "Eventos recibidos" to d.eventos.toString(),
            "Último evento" to "${d.ultimoEvento} (${hace(d.ultimoEventoT)})",
            "App al frente (Umbral cree)" to d.paquete,
            "Dominio" to d.dominio.ifEmpty { "—" },
            "Modo" to (a?.let { it.modo.nombre + if (it.modo.bloquea) " (bloquea ${it.modo.apps.size} apps)" else " (sin bloqueo)" } ?: "ninguno"),
            "Bloqueo calculado" to d.bloqueo,
            "Última capa" to d.ultimaCapa,
            "Error" to d.error.ifEmpty { "ninguno" },
            "Sincronización" to Sincro.estado,
            "Cambios de app" to d.cambios.joinToString("\n").ifEmpty { "—" },
        )
        lineas.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(k, Modifier.weight(0.45f), style = MaterialTheme.typography.bodySmall, color = l.p.muted)
                Text(v, Modifier.weight(0.55f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TarjetaSincro(e: Estado) {
    val l = look()
    val ctx = LocalContext.current
    val a = e.ajustes
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            ahora = System.currentTimeMillis()
        }
    }
    val portapapeles = ctx.getSystemService(android.content.ClipboardManager::class.java)

    fun guardar(f: (Ajustes) -> Ajustes) {
        Almacen.cambiar { it.copy(ajustes = f(it.ajustes)) }
        ServicioUmbral.reiniciarSincro(ctx)
    }
    fun pegar() {
        val texto = portapapeles?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
        val r = Sincro.leerCodigo(texto)
        if (r == null) {
            Toast.makeText(ctx, "Copia primero el código del PC (empieza con umbral1|)", Toast.LENGTH_LONG).show()
            return
        }
        Sincro.olvidarUltimo(ctx)
        guardar { it.copy(sincro = true, tema = r.first, clave = r.second) }
        Toast.makeText(ctx, "Código guardado", Toast.LENGTH_SHORT).show()
    }
    fun crear() {
        val (t, c) = Sincro.nuevoCodigo()
        Sincro.olvidarUltimo(ctx)
        guardar { it.copy(sincro = true, tema = t, clave = c) }
    }

    Tarjeta {
        Etiqueta("Sincronización con el PC")
        Spacer(Modifier.height(6.dp))
        Text(
            "Al activar o salir de Estudio, Concentración o Juego en un equipo, el otro hace lo mismo. Va por ntfy, cifrado con tu código.",
            style = MaterialTheme.typography.bodySmall, color = l.p.muted,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sincronizar", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            androidx.compose.material3.Switch(
                a.sincro,
                { v -> if (v && (a.tema.isBlank() || a.clave.isBlank())) crear() else guardar { it.copy(sincro = v) } },
                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = l.p.accent, checkedThumbColor = l.p.onAccent),
            )
        }
        // Se lee `ahora` siempre: así la tarjeta se vuelve a pintar cada 2 s con el estado real de la conexión.
        val tic = ahora
        val estado = when {
            !a.sincro -> "apagada"
            Sincro.ultimo > 0 -> "${Sincro.estado} · último mensaje hace ${(tic - Sincro.ultimo) / 60_000} min"
            else -> Sincro.estado
        }
        Fila("Estado", estado)
        if (a.tema.isNotBlank() && a.clave.isNotBlank()) {
            val cod = Sincro.codigo(a.tema, a.clave)
            Text(cod, style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = l.p.muted)
            Spacer(Modifier.height(8.dp))
            Boton("Copiar código", {
                portapapeles?.setPrimaryClip(android.content.ClipData.newPlainText("Umbral", cod))
                Toast.makeText(ctx, "Código copiado", Toast.LENGTH_SHORT).show()
            }, Modifier.fillMaxWidth(), secundario = true)
            Spacer(Modifier.height(8.dp))
        }
        Boton("Pegar código del PC", { pegar() }, Modifier.fillMaxWidth(), secundario = a.tema.isNotBlank())
        if (a.tema.isBlank()) {
            Spacer(Modifier.height(8.dp))
            Boton("Crear código aquí", { crear() }, Modifier.fillMaxWidth(), secundario = true)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "En el PC: Umbral → Ajustes → Celular. Copia el código de allá (o escanea su QR con la cámara) y toca «Pegar código del PC».",
            style = MaterialTheme.typography.bodySmall, color = l.p.muted,
        )
    }
}
