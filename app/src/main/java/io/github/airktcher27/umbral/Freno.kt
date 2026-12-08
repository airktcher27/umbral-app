package io.github.airktcher27.umbral

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import java.util.Locale

/** Lo que se hará cuando termine la espera. */
data class PedidoFreno(val titulo: String, val texto: String, val confirmar: String, val accion: () -> Unit)

/**
 * El freno: una espera (1 minuto por defecto) antes de salir de un modo o abrir algo bloqueado.
 * Si sales de la pantalla, la cuenta vuelve a empezar.
 */
@Composable
fun Freno(pedido: PedidoFreno, espera: Int, onCancelar: () -> Unit) {
    val l = look()
    var restante by remember { mutableIntStateOf(espera) }
    var enPantalla by remember { mutableStateOf(true) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_PAUSE -> { enPantalla = false; restante = espera }
                Lifecycle.Event.ON_RESUME -> enPantalla = true
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(restante, enPantalla) {
        if (enPantalla && restante > 0) {
            delay(1000)
            restante -= 1
        }
    }

    Box(Modifier.fillMaxSize().background(l.p.bg).statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (l.f.tinta) {
                Image(painterResource(R.drawable.gato), contentDescription = null, modifier = Modifier.size(130.dp))
                Spacer(Modifier.height(12.dp))
            }
            Etiqueta("Freno")
            Spacer(Modifier.height(8.dp))
            Text(pedido.titulo, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(28.dp))
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { 1f - restante / espera.toFloat() },
                    modifier = Modifier.size(170.dp),
                    color = l.p.accent,
                    trackColor = l.p.surface2,
                    strokeWidth = 10.dp,
                    strokeCap = StrokeCap.Round,
                )
                Text(
                    String.format(Locale.ROOT, "%d:%02d", restante / 60, restante % 60),
                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = l.f.numeros),
                )
            }
            Spacer(Modifier.height(28.dp))
            Text(
                if (restante > 0) pedido.texto else "Listo. Si todavía lo quieres, sigue.",
                style = MaterialTheme.typography.bodyLarge, color = l.p.muted, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Boton("Mejor no", onCancelar, Modifier.weight(1f), secundario = true)
                Boton(pedido.confirmar, pedido.accion, Modifier.weight(1f), enabled = restante == 0)
            }
        }
    }
}

/** La pantalla que tapa una app o un sitio bloqueado. */
class BloqueoActivity : ComponentActivity() {
    companion object {
        fun intent(ctx: Context, clave: String, etiqueta: String, paquete: String): Intent =
            Intent(ctx, BloqueoActivity::class.java)
                .putExtra("clave", clave).putExtra("etiqueta", etiqueta).putExtra("paquete", paquete)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    private var clave by mutableStateOf("")
    private var etiqueta by mutableStateOf("")
    private var paquete = ""

    private fun leer(i: Intent) {
        clave = i.getStringExtra("clave") ?: ""
        etiqueta = i.getStringExtra("etiqueta") ?: ""
        paquete = i.getStringExtra("paquete") ?: ""
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Almacen.iniciar(this)
        leer(intent)
        onBackPressedDispatcher.addCallback(this) { alInicio() }
        setContent {
            val e by Almacen.estado.collectAsState()
            UmbralTema(e.ajustes) { PantallaBloqueo(e) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        leer(intent)
    }

    private fun alInicio() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun volverALaApp() {
        if (paquete.isNotEmpty()) Apps.abrir(this, paquete)
        finish()
    }

    @Composable
    private fun PantallaBloqueo(e: Estado) {
        val l = look()
        val ctx = LocalContext.current
        val a = Motor.activo(e)
        var pedido by remember { mutableStateOf<PedidoFreno?>(null) }

        pedido?.let { Freno(it, e.ajustes.espera) { pedido = null }; return }

        Box(Modifier.fillMaxSize().background(l.p.bg).statusBarsPadding().navigationBarsPadding()) {
            Column(
                Modifier.fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (l.f.tinta) {
                    Image(painterResource(R.drawable.gato), contentDescription = null, modifier = Modifier.size(150.dp))
                    Spacer(Modifier.height(16.dp))
                }
                Etiqueta(a?.modo?.nombre?.let { "Modo $it" } ?: "Umbral")
                Spacer(Modifier.height(8.dp))
                Text(etiqueta, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        a == null -> "Ya no hay un modo activo."
                        a.hasta == null -> "Está bloqueado mientras sigas en ${a.modo.nombre}."
                        else -> "Está bloqueado hasta las ${Tiempo.hora(ctx, a.hasta)}."
                    },
                    style = MaterialTheme.typography.bodyLarge, color = l.p.muted, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(36.dp))
                Boton("Volver a lo mío", { alInicio() }, Modifier.fillMaxWidth())
                if (a != null) {
                    Spacer(Modifier.height(12.dp))
                    Boton("Solo ${e.ajustes.minutosPase} minutos", {
                        pedido = PedidoFreno(
                            titulo = "¿${e.ajustes.minutosPase} minutos en $etiqueta?",
                            texto = "Espera un momento. Al terminar el pase, Umbral lo vuelve a cerrar y anota si volviste a tiempo.",
                            confirmar = "Abrir",
                        ) {
                            Motor.darPase(ctx, clave, etiqueta)
                            volverALaApp()
                        }
                    }, Modifier.fillMaxWidth(), secundario = true)
                    Spacer(Modifier.height(12.dp))
                    Boton("Salir de ${a.modo.nombre}", {
                        pedido = PedidoFreno(
                            titulo = "¿Salir de ${a.modo.nombre}?",
                            texto = "Espera un momento. Si cuando termine todavía quieres salir, puedes hacerlo.",
                            confirmar = "Salir",
                        ) {
                            Motor.salir(ctx)
                            volverALaApp()
                        }
                    }, Modifier.fillMaxWidth(), secundario = true, letra = l.p.alert)
                }
            }
        }
    }
}

/** Puerta para el widget, el mosaico y el aviso: activa o sale de un modo (con freno si hace falta). */
class AccionActivity : ComponentActivity() {
    companion object {
        fun activar(ctx: Context, modoId: String): Intent =
            Intent(ctx, AccionActivity::class.java).setAction("activar:$modoId").putExtra("modo", modoId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun salir(ctx: Context): Intent =
            Intent(ctx, AccionActivity::class.java).setAction("salir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Almacen.iniciar(this)
        val e = Almacen.actual
        val a = Motor.activo(e)
        val salir = intent.action == "salir"
        val modoId = intent.getStringExtra("modo")
        val destino = e.modos.find { it.id == modoId }

        if (salir && a == null) { finish(); return }
        if (!salir && (destino == null || a?.modo?.id == destino.id)) {
            destino?.let { Toast.makeText(this, "Ya estás en ${it.nombre}", Toast.LENGTH_SHORT).show() }
            finish(); return
        }
        val hacer = {
            if (salir) {
                Motor.salir(this)
                Toast.makeText(this, "Saliste de ${a?.modo?.nombre}", Toast.LENGTH_SHORT).show()
            } else if (destino != null) {
                Motor.activar(this, destino.id, null)
                Toast.makeText(this, "${destino.nombre} activado", Toast.LENGTH_SHORT).show()
            }
            finish()
        }
        if (a == null || !a.modo.bloquea) { hacer(); return }

        val pedido = PedidoFreno(
            titulo = if (salir) "¿Salir de ${a.modo.nombre}?" else "¿Cambiar de ${a.modo.nombre} a ${destino?.nombre}?",
            texto = "Espera un momento. Si cuando termine todavía quieres, puedes hacerlo.",
            confirmar = if (salir) "Salir" else "Cambiar",
            accion = hacer,
        )
        setContent {
            val est by Almacen.estado.collectAsState()
            UmbralTema(est.ajustes) { Freno(pedido, est.ajustes.espera) { finish() } }
        }
    }
}
