package io.github.airktcher27.umbral

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PantallaModos(e: Estado, ahora: Long, onEditar: (String) -> Unit) {
    val l = look()
    val a = Motor.activo(e, ahora)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Encabezado("Modos", subtitulo = "Qué bloquea cada uno")
        Column(
            Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            e.modos.forEach { m ->
                Tarjeta(onClick = { onEditar(m.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.nombre, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        if (a?.modo?.id == m.id) Etiqueta("Activo", l.p.ok)
                    }
                    Text(
                        if (m.bloquea) "${m.apps.size} apps · ${m.sitios.size} sitios bloqueados" else "Sin bloqueos",
                        style = MaterialTheme.typography.bodyMedium, color = l.p.muted,
                    )
                    if (m.horarios.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        m.horarios.forEach { h -> Text(Tiempo.horario(h), style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            Boton("Nuevo modo", { onEditar("nuevo") }, Modifier.fillMaxWidth(), secundario = true)
            Text(
                "En el celular, un modo sin bloqueos (como Juego) solo cuenta el tiempo. En el PC también acomodará las ventanas.",
                style = MaterialTheme.typography.bodySmall, color = l.p.muted,
            )
        }
    }
}

@Composable
private fun campoColores() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = look().p.ink, unfocusedBorderColor = look().p.line,
    focusedLabelColor = look().p.ink, cursorColor = look().p.ink,
)

@Composable
fun EditarModo(e: Estado, id: String, onCerrar: () -> Unit) {
    val l = look()
    val ctx = LocalContext.current
    val original = e.modos.find { it.id == id }
    var nombre by rememberSaveable { mutableStateOf(original?.nombre ?: "") }
    var bloquea by rememberSaveable { mutableStateOf(original?.bloquea ?: true) }
    var apps by remember { mutableStateOf(original?.apps ?: emptySet()) }
    var sitios by remember { mutableStateOf(original?.sitios ?: emptyList()) }
    var horarios by remember { mutableStateOf(original?.horarios ?: emptyList()) }
    var eligiendo by rememberSaveable { mutableStateOf(false) }
    var nuevoSitio by rememberSaveable { mutableStateOf("") }
    var dialogoHorario by remember { mutableStateOf(false) }
    var confirmarBorrar by remember { mutableStateOf(false) }

    if (eligiendo) {
        BackHandler { eligiendo = false }
        SelectorApps(apps) { apps = it; eligiendo = false }
        return
    }

    fun agregarSitio() {
        Web.dominioDe(nuevoSitio)?.let { d -> if (d !in sitios) sitios = sitios + d }
        nuevoSitio = ""
    }

    Column(Modifier.fillMaxSize().background(l.p.bg).imePadding().verticalScroll(rememberScrollState())) {
        Encabezado(if (original == null) "Nuevo modo" else nombre.ifBlank { "Modo" }, subtitulo = "Editar modo", atras = onCerrar)
        Column(
            Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 28.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, singleLine = true,
                shape = RoundedCornerShape(l.f.radioControl.coerceAtMost(24.dp)), colors = campoColores(),
            )
            Tarjeta {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Bloquea apps y sitios", style = MaterialTheme.typography.titleMedium)
                        Text("Apágalo para modos que solo cuentan el tiempo, como Juego.", style = MaterialTheme.typography.bodySmall, color = l.p.muted)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        bloquea, { bloquea = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = l.p.accent, checkedThumbColor = l.p.onAccent),
                    )
                }
            }
            if (bloquea) {
                Tarjeta {
                    Etiqueta("Apps bloqueadas")
                    Spacer(Modifier.height(6.dp))
                    if (apps.isEmpty()) Text("Ninguna todavía.", color = l.p.muted)
                    apps.sortedBy { Apps.etiqueta(ctx, it).lowercase(ES) }.forEach { pkg ->
                        FilaApp(pkg) { IconButton({ apps = apps - pkg }) { Icon(Icons.Filled.Close, "Quitar") } }
                    }
                    Spacer(Modifier.height(8.dp))
                    Boton("Elegir apps", { eligiendo = true }, Modifier.fillMaxWidth(), secundario = true)
                }
                Tarjeta {
                    Etiqueta("Sitios bloqueados")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Solo con el bloqueo de sitios (opcional, en Ajustes). En Chrome, Brave, Edge, Firefox, Samsung Internet, Opera, Vivaldi, Kiwi y DuckDuckGo. Un dominio incluye sus subdominios.",
                        style = MaterialTheme.typography.bodySmall, color = l.p.muted,
                    )
                    Spacer(Modifier.height(6.dp))
                    sitios.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            IconButton({ sitios = sitios - s }) { Icon(Icons.Filled.Close, "Quitar") }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            nuevoSitio, { nuevoSitio = it }, Modifier.weight(1f),
                            placeholder = { Text("p. ej. youtube.com") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { agregarSitio() }),
                            shape = RoundedCornerShape(l.f.radioControl.coerceAtMost(24.dp)), colors = campoColores(),
                        )
                        IconButton({ agregarSitio() }) { Icon(Icons.Filled.Add, "Agregar sitio") }
                    }
                }
            }
            Tarjeta {
                Etiqueta("Horarios")
                Spacer(Modifier.height(4.dp))
                Text("En estos horarios el modo se activa solo.", style = MaterialTheme.typography.bodySmall, color = l.p.muted)
                Spacer(Modifier.height(6.dp))
                horarios.forEachIndexed { i, h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Tiempo.horario(h), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton({ horarios = horarios.filterIndexed { j, _ -> j != i } }) { Icon(Icons.Filled.Close, "Quitar") }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Boton("Agregar horario", { dialogoHorario = true }, Modifier.fillMaxWidth(), secundario = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (original != null && e.modos.size > 1) {
                    Boton("Eliminar", { confirmarBorrar = true }, Modifier.weight(1f), secundario = true, letra = l.p.alert)
                }
                Boton("Guardar", {
                    val m = Modo(original?.id ?: Almacen.nuevoId(), nombre.trim(), bloquea, apps, sitios, horarios)
                    Almacen.cambiar { s ->
                        s.copy(modos = if (original == null) s.modos + m else s.modos.map { if (it.id == m.id) m else it })
                    }
                    Motor.revisar(ctx, forzar = true)
                    onCerrar()
                }, Modifier.weight(1f), enabled = nombre.isNotBlank())
            }
        }
    }

    if (dialogoHorario) DialogoHorario({ horarios = horarios + it; dialogoHorario = false }) { dialogoHorario = false }

    if (confirmarBorrar && original != null) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            title = { Text("¿Eliminar ${original.nombre}?") },
            text = { Text("Se borra el modo con sus apps, sitios y horarios. El registro se queda.") },
            confirmButton = {
                TextButton({
                    Almacen.cambiar { s ->
                        s.copy(
                            modos = s.modos.filter { it.id != original.id },
                            manual = if (s.manual?.modoId == original.id) null else s.manual,
                        )
                    }
                    Motor.revisar(ctx, forzar = true)
                    confirmarBorrar = false
                    onCerrar()
                }) { Text("Eliminar", color = l.p.alert) }
            },
            dismissButton = { TextButton({ confirmarBorrar = false }) { Text("Cancelar", color = l.p.ink) } },
            containerColor = l.p.surface,
        )
    }
}

@Composable
private fun FilaApp(paquete: String, final: @Composable () -> Unit) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val icono = remember(paquete) { Apps.icono(ctx, paquete) }
        if (icono != null) Image(icono, null, Modifier.size(32.dp)) else Box(Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Text(Apps.etiqueta(ctx, paquete), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        final()
    }
}

@Composable
private fun SelectorApps(seleccion: Set<String>, onListo: (Set<String>) -> Unit) {
    val l = look()
    val ctx = LocalContext.current
    val lista by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.Default) {
            Apps.instaladas(ctx).sortedWith(compareBy({ it.first !in seleccion }, { it.second.lowercase(ES) }))
        }
    }
    var sel by remember { mutableStateOf(seleccion) }
    var busca by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(l.p.bg)) {
        Encabezado("Elegir apps", subtitulo = "${sel.size} elegidas", atras = { onListo(sel) })
        OutlinedTextField(
            busca, { busca = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            placeholder = { Text("Buscar") }, singleLine = true, leadingIcon = { Icon(Icons.Filled.Search, null) },
            shape = RoundedCornerShape(100.dp), colors = campoColores(),
        )
        val todas = lista
        if (todas == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = l.p.accent) }
        } else {
            val q = busca.trim().lowercase(ES)
            val filtradas = if (q.isEmpty()) todas else todas.filter { it.second.lowercase(ES).contains(q) }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                items(filtradas, key = { it.first }) { (pkg, _) ->
                    val marcado = pkg in sel
                    Box(Modifier.fillMaxWidth().clickable { sel = if (marcado) sel - pkg else sel + pkg }.padding(horizontal = 8.dp)) {
                        FilaApp(pkg) {
                            Checkbox(
                                marcado, { sel = if (marcado) sel - pkg else sel + pkg },
                                colors = CheckboxDefaults.colors(checkedColor = l.p.accent, checkmarkColor = l.p.onAccent),
                            )
                        }
                    }
                }
            }
        }
        Boton("Listo", { onListo(sel) }, Modifier.fillMaxWidth().padding(20.dp).navigationBarsPadding())
    }
}

@Composable
private fun DialogoHorario(onListo: (Horario) -> Unit, onCancelar: () -> Unit) {
    val l = look()
    val ctx = LocalContext.current
    var dias by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) }
    var inicio by remember { mutableIntStateOf(8 * 60) }
    var fin by remember { mutableIntStateOf(12 * 60) }

    fun pedirHora(actual: Int, f: (Int) -> Unit) {
        TimePickerDialog(ctx, { _, h, m -> f(h * 60 + m) }, actual / 60, actual % 60, DateFormat.is24HourFormat(ctx)).show()
    }

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Nuevo horario") },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { d ->
                        Pildora(Tiempo.letra(d), d in dias, { dias = if (d in dias) dias - d else dias + d })
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Boton("Desde ${Tiempo.hhmm(inicio)}", { pedirHora(inicio) { inicio = it } }, Modifier.weight(1f), secundario = true)
                    Boton("Hasta ${Tiempo.hhmm(fin)}", { pedirHora(fin) { fin = it } }, Modifier.weight(1f), secundario = true)
                }
                if (fin < inicio) {
                    Spacer(Modifier.height(8.dp))
                    Text("Termina al día siguiente.", style = MaterialTheme.typography.bodySmall, color = l.p.muted)
                }
            }
        },
        confirmButton = {
            TextButton({ onListo(Horario(dias, inicio, fin)) }, enabled = dias.isNotEmpty() && inicio != fin) {
                Text("Agregar", color = if (dias.isNotEmpty() && inicio != fin) l.p.ink else l.p.muted)
            }
        },
        dismissButton = { TextButton(onCancelar) { Text("Cancelar", color = l.p.ink) } },
        containerColor = l.p.surface,
    )
}
