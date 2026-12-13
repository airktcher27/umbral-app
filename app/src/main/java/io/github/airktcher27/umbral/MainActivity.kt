package io.github.airktcher27.umbral

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var servicioOk by mutableStateOf(false)

    private val pedirAvisos = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        Motor.revisar(this, forzar = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Almacen.iniciar(this)
        Avisos.canal(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) pedirAvisos.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val e by Almacen.estado.collectAsState()
            UmbralTema(e.ajustes) { App(e, servicioOk) }
        }
    }

    override fun onResume() {
        super.onResume()
        servicioOk = Permisos.listo(this)
        ServicioUmbral.iniciar(this)
        Motor.revisar(this, forzar = true)
    }
}

private data class Pestana(val nombre: String, val icono: ImageVector)

private val PESTANAS = listOf(
    Pestana("Hoy", Icons.Filled.Home),
    Pestana("Modos", Icons.Filled.Lock),
    Pestana("Registro", Icons.AutoMirrored.Filled.List),
    Pestana("Ajustes", Icons.Filled.Settings),
)

@Composable
fun App(e: Estado, servicioOk: Boolean) {
    val l = look()
    val ctx = LocalContext.current
    var pestana by rememberSaveable { mutableIntStateOf(0) }
    var editando by rememberSaveable { mutableStateOf<String?>(null) }
    var freno by remember { mutableStateOf<PedidoFreno?>(null) }
    var ahora by remember { mutableLongStateOf(Motor.ahora()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            ahora = Motor.ahora()
            Motor.revisar(ctx)
        }
    }
    // Cualquier cambio del estado refresca la hora (p. ej. al activar un modo).
    LaunchedEffect(e) { ahora = Motor.ahora() }

    BackHandler(enabled = freno != null) { freno = null }
    BackHandler(enabled = freno == null && editando != null) { editando = null }

    val m = mov()
    Box(Modifier.fillMaxSize().background(l.p.bg)) {
        AnimatedContent(targetState = editando, transitionSpec = { fundido(m) }, label = "editar") { id ->
            if (id != null) {
                EditarModo(e, id) { editando = null }
            } else {
                Scaffold(
                    containerColor = l.p.bg,
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        NavigationBar(containerColor = l.p.surface) {
                            PESTANAS.forEachIndexed { i, p ->
                                NavigationBarItem(
                                    selected = pestana == i,
                                    onClick = { pestana = i },
                                    icon = { Icon(p.icono, contentDescription = null) },
                                    label = { Text(p.nombre) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = l.p.onAccent, indicatorColor = l.p.accent,
                                        selectedTextColor = l.p.ink, unselectedIconColor = l.p.muted, unselectedTextColor = l.p.muted,
                                    ),
                                )
                            }
                        }
                    },
                ) { pad ->
                    Box(Modifier.padding(pad)) {
                        AnimatedContent(
                            targetState = pestana,
                            transitionSpec = { pasoPestana(m, initialState, targetState) },
                            label = "pestana",
                        ) { pg ->
                            when (pg) {
                                0 -> PantallaHoy(e, ahora, servicioOk) { freno = it }
                                1 -> PantallaModos(e, ahora) { modoId ->
                                    val a = Motor.activo(e, ahora)
                                    if (a != null && a.modo.bloquea && a.modo.id == modoId) {
                                        freno = PedidoFreno(
                                            titulo = "¿Editar ${a.modo.nombre} mientras está activo?",
                                            texto = "Cambiar lo que bloquea un modo activo también es una salida. Espera un momento.",
                                            confirmar = "Editar",
                                        ) { freno = null; editando = modoId }
                                    } else {
                                        editando = modoId
                                    }
                                }
                                2 -> PantallaRegistro(e, ahora)
                                else -> PantallaAjustes(e, ahora, servicioOk)
                            }
                        }
                    }
                }
            }
        }
        // El freno aparece con un fundido y se va al instante (sus botones no quedan vivos mientras se va)
        AnimatedVisibility(
            visible = freno != null,
            enter = if (m.nivel == NivelMov.APAGADO) EnterTransition.None else fadeIn(tween(m.ms(160, 110))),
            exit = ExitTransition.None,
            label = "freno",
        ) {
            freno?.let { f -> Freno(f.copy(accion = { freno = null; f.accion() }), e.ajustes.espera) { freno = null } }
        }
    }
}

/** Entrar y salir de Editar modo: fundido (Completo y Suave) o nada (Apagado). */
private fun fundido(m: Mov): ContentTransform {
    val d = m.ms(180, 120)
    if (d == 0) return EnterTransition.None togetherWith ExitTransition.None
    return fadeIn(tween(d)) togetherWith fadeOut(tween(d * 2 / 3))
}

/** Cambio de pestaña: en Completo además entra un poco desde el lado hacia el que vas. */
private fun pasoPestana(m: Mov, desde: Int, hacia: Int): ContentTransform {
    val d = m.ms(180, 120)
    if (d == 0) return EnterTransition.None togetherWith ExitTransition.None
    val sale = fadeOut(tween(d * 2 / 3))
    val entra = if (m.nivel == NivelMov.COMPLETO) {
        val dir = if (hacia >= desde) 1 else -1
        fadeIn(tween(d)) + slideInHorizontally(tween(d)) { ancho -> dir * ancho / 24 }
    } else {
        fadeIn(tween(d))
    }
    return entra togetherWith sale
}
