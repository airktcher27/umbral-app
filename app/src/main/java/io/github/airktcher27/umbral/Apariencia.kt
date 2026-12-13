package io.github.airktcher27.umbral

import android.app.Activity
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.view.WindowCompat

/** Sistema de diseño «Apps de Mateo»: los mismos valores que temas.css. */
data class Paleta(
    val bg: Color, val surface: Color, val surface2: Color,
    val ink: Color, val muted: Color, val line: Color,
    val accent: Color, val onAccent: Color, val accentSoft: Color,
    val highlight: Color, val warm: Color, val ok: Color, val alert: Color,
    val oscuro: Boolean,
)

data class Forma(
    val display: FontFamily, val body: FontFamily, val numeros: FontFamily,
    val radioTarjeta: Dp, val radioControl: Dp, val tracking: Float,
    /** Gatitos y Tinta: contornos gruesos, barra de tinta con gotas y gatos. */
    val tinta: Boolean,
    val mayus: Boolean,
)

data class Look(val p: Paleta, val f: Forma)

val LocalLook = staticCompositionLocalOf<Look> { error("Falta UmbralTema") }

@Composable
fun look(): Look = LocalLook.current

/**
 * Movimiento (diseno-apps 1.0). Completo: fundidos y un leve desplazamiento; Suave: solo fundidos cortos;
 * Apagado: nada se mueve. «Según el sistema» queda en Apagado si Android tiene quitadas las animaciones
 * (Accesibilidad → Quitar animaciones, o la escala de animación en 0).
 */
enum class NivelMov { COMPLETO, SUAVE, APAGADO }

data class Mov(val nivel: NivelMov) {
    /** Duración en ms según el nivel (máximo 200). */
    fun ms(completo: Int, suave: Int = completo * 2 / 3): Int = when (nivel) {
        NivelMov.COMPLETO -> completo
        NivelMov.SUAVE -> suave
        NivelMov.APAGADO -> 0
    }

    fun <T> spec(completo: Int, suave: Int = completo * 2 / 3): AnimationSpec<T> {
        val d = ms(completo, suave)
        return if (d == 0) snap<T>() else tween<T>(d)
    }
}

val LocalMov = staticCompositionLocalOf { Mov(NivelMov.COMPLETO) }

@Composable
fun mov(): Mov = LocalMov.current

object Movimiento {
    val OPCIONES = listOf("sistema" to "Según el sistema", "completo" to "Completo", "suave" to "Suave", "apagado" to "Apagado")

    fun animacionesDelSistema(ctx: Context): Boolean =
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
            .getOrDefault(true)

    fun nivel(ajuste: String, sistema: Boolean): NivelMov = when (ajuste) {
        "completo" -> NivelMov.COMPLETO
        "suave" -> NivelMov.SUAVE
        "apagado" -> NivelMov.APAGADO
        else -> if (sistema) NivelMov.COMPLETO else NivelMov.APAGADO
    }
}

private fun c(h: Long) = Color(0xFF000000 or h)

private fun p(
    bg: Long, surface: Long, s2: Long, ink: Long, muted: Long, line: Long,
    accent: Long, onA: Long, soft: Long, hi: Long, warm: Long, ok: Long, alert: Long, oscuro: Boolean,
) = Paleta(c(bg), c(surface), c(s2), c(ink), c(muted), c(line), c(accent), c(onA), c(soft), c(hi), c(warm), c(ok), c(alert), oscuro)

private fun familia(res: Int) = FontFamily(
    Font(res, FontWeight.Normal), Font(res, FontWeight.Medium), Font(res, FontWeight.SemiBold),
    Font(res, FontWeight.Bold), Font(res, FontWeight.ExtraBold),
)

object Apariencia {
    val ESTILOS = listOf(
        "sereno" to "Sereno", "daylight" to "Daylight", "panel" to "Panel", "gatitos" to "Gatitos", "tinta" to "Tinta",
        "sobrio" to "Sobrio",
    )
    /** Tonos de Sobrio (id → nombre). */
    val TONOS get() = Sobrio.nombres
    val MODOS = listOf("auto" to "Automático", "claro" to "Claro", "oscuro" to "Oscuro", "negro" to "Negro")

    private val FRAUNCES by lazy { familia(R.font.fraunces) }
    private val MANROPE by lazy { familia(R.font.manrope) }
    private val OUTFIT by lazy { familia(R.font.outfit) }
    private val SPACE by lazy { familia(R.font.spacegrotesk) }
    private val DOT by lazy { FontFamily(Font(R.font.dotgothic16)) }
    private val FREDOKA by lazy { familia(R.font.fredoka) }
    private val NUNITO by lazy { familia(R.font.nunito) }
    private val MONTSERRAT by lazy { familia(R.font.montserrat) }
    private val JAKARTA by lazy { familia(R.font.plusjakartasans) }

    fun modoEfectivo(a: Ajustes, sistemaOscuro: Boolean) = when (a.modoColor) {
        "claro", "oscuro", "negro" -> a.modoColor
        else -> if (sistemaOscuro) "oscuro" else "claro"
    }

    fun paleta(a: Ajustes, sistemaOscuro: Boolean) = paleta(a.estilo, modoEfectivo(a, sistemaOscuro), a.tono)

    /** Sobrio: los colores de diseno-apps (SobrioColores.kt) en la forma de Paleta. */
    private fun sobrio(modo: String, tono: String): Paleta {
        val s = Sobrio.colores(tono, modo)
        return Paleta(
            s.bg, s.surface, s.surface2, s.ink, s.muted, s.line, s.accent, s.onAccent, s.accentSoft,
            s.highlight, s.warm, s.ok, s.alert, oscuro = modo != "claro",
        )
    }

    fun paleta(estilo: String, modo: String, tono: String = Sobrio.TONO_POR_DEFECTO): Paleta {
        if (estilo == "sobrio") return sobrio(modo, tono)
        val (claro, oscuro, negro) = when (estilo) {
            "daylight" -> Triple(
                p(0xf7f5f0, 0xffffff, 0xe6e8f8, 0x1d2252, 0x565b80, 0xe8e6ef, 0x1d2252, 0xffffff, 0xdadff6, 0x7c84d6, 0xf7de7e, 0x2f7349, 0xc2492f, false),
                p(0x14162b, 0x1d2040, 0x2a2e58, 0xecedfa, 0xa3a7cc, 0x2e3263, 0xf7de7e, 0x14162b, 0x2a2e58, 0x9ea5ec, 0xf7de7e, 0x6fc08f, 0xef8a6e, true),
                listOf(0x000000L, 0x0c0d1aL, 0x171932L, 0x1f2242L),
            )
            "panel" -> Triple(
                p(0xe4e6d3, 0xf4f5ea, 0xd6d9c2, 0x1e201b, 0x4a4d40, 0xc6c9b0, 0xee6b2f, 0x161714, 0xf6d3bf, 0x23241f, 0xe8c547, 0x3e7b45, 0xb23a1e, false),
                p(0x161714, 0x23241f, 0x2e2f29, 0xecebe4, 0xa3a499, 0x34352f, 0xee6b2f, 0x161714, 0x3a2a20, 0xd6d9c2, 0xe8c547, 0x8cc084, 0xf08a5d, true),
                listOf(0x000000L, 0x111210L, 0x1c1d19L, 0x262722L),
            )
            "gatitos" -> Triple(
                p(0xfbf7f0, 0xffffff, 0xfde6d0, 0x1e1b33, 0x55516b, 0x1e1b33, 0xf9c393, 0x1e1b33, 0xfde6d0, 0x1e1b33, 0xf9c393, 0x2f7349, 0xb8402a, false),
                p(0x1e1b33, 0x2a2744, 0x383452, 0xf7f2ea, 0xbdb8d2, 0xf7f2ea, 0xf9c393, 0x1e1b33, 0x4a3d48, 0x14122a, 0xf9c393, 0x7cc99a, 0xf08a6e, true),
                listOf(0x000000L, 0x12111cL, 0x1f1d30L, 0xf7f2eaL),
            )
            "tinta" -> Triple(
                p(0xf3f2ee, 0xffffff, 0xe9e8e3, 0x111111, 0x4f4e4a, 0x111111, 0x111111, 0xffffff, 0xe4e3de, 0x111111, 0xd9d7d0, 0x2f6f3a, 0xb3261e, false),
                p(0x121212, 0x1c1c1c, 0x292929, 0xf2f2f2, 0xb0b0b0, 0xf2f2f2, 0xf2f2f2, 0x111111, 0x2e2e2e, 0x000000, 0x3a3a3a, 0x7cc99a, 0xf08a6e, true),
                listOf(0x000000L, 0x0e0e0eL, 0x1a1a1aL, 0xf2f2f2L),
            )
            else -> Triple( // sereno
                p(0xf2ede3, 0xfbf8f2, 0xe3e6d6, 0x23291f, 0x5e6357, 0xe2dacb, 0x33452f, 0xf2ede3, 0xdce3d0, 0x8da27e, 0xc9a26b, 0x3d7339, 0xb5462e, false),
                p(0x1a1d18, 0x23271f, 0x2d3328, 0xece8dd, 0xa6a898, 0x363c31, 0xa9c29a, 0x172014, 0x2f3a2a, 0x7e9670, 0xd9b57f, 0x7db874, 0xe07a5f, true),
                listOf(0x000000L, 0x0e100dL, 0x181b16L, 0x22261fL),
            )
        }
        return when (modo) {
            "claro" -> claro
            "negro" -> oscuro.copy(
                bg = c(negro[0]), surface = c(negro[1]), surface2 = c(negro[2]), line = c(negro[3]),
                highlight = if (estilo == "gatitos") c(0x000000) else oscuro.highlight,
            )
            else -> oscuro
        }
    }

    fun forma(estilo: String): Forma = when (estilo) {
        "daylight" -> Forma(OUTFIT, OUTFIT, OUTFIT, 28.dp, 22.dp, 0.24f, tinta = false, mayus = false)
        "panel" -> Forma(SPACE, SPACE, DOT, 20.dp, 12.dp, 0.12f, tinta = false, mayus = false)
        "gatitos" -> Forma(FREDOKA, NUNITO, FREDOKA, 24.dp, 100.dp, 0.18f, tinta = true, mayus = false)
        "tinta" -> Forma(MONTSERRAT, NUNITO, MONTSERRAT, 22.dp, 100.dp, 0.2f, tinta = true, mayus = true)
        "sobrio" -> Forma(JAKARTA, JAKARTA, JAKARTA, 28.dp, 14.dp, 0.14f, tinta = false, mayus = false)
        else -> Forma(FRAUNCES, MANROPE, FRAUNCES, 26.dp, 20.dp, 0.2f, tinta = false, mayus = false)
    }
}

@Composable
fun UmbralTema(ajustes: Ajustes, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val m = Mov(Movimiento.nivel(ajustes.movimiento, Movimiento.animacionesDelSistema(ctx)))
    // Al cambiar de estilo, tono o modo, los colores pasan de uno a otro (nunca bloquea)
    val p = animarPaleta(Apariencia.paleta(ajustes, isSystemInDarkTheme()), m)
    val f = Apariencia.forma(ajustes.estilo)
    val esquema = if (p.oscuro) darkColorScheme(
        primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.ink,
        secondary = p.highlight, onSecondary = p.bg, secondaryContainer = p.accentSoft, onSecondaryContainer = p.ink,
        tertiary = p.warm, background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
        surfaceVariant = p.surface2, onSurfaceVariant = p.muted, outline = p.line, outlineVariant = p.line, error = p.alert,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface2, surfaceContainerHighest = p.surface2,
        surfaceContainerLow = p.surface, surfaceContainerLowest = p.bg,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.ink,
        secondary = p.highlight, onSecondary = p.bg, secondaryContainer = p.accentSoft, onSecondaryContainer = p.ink,
        tertiary = p.warm, background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
        surfaceVariant = p.surface2, onSurfaceVariant = p.muted, outline = p.line, outlineVariant = p.line, error = p.alert,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface2, surfaceContainerHighest = p.surface2,
        surfaceContainerLow = p.surface, surfaceContainerLowest = p.bg,
    )
    val b = Typography()
    val tipos = Typography(
        displayLarge = b.displayLarge.copy(fontFamily = f.display, fontWeight = FontWeight.SemiBold),
        displayMedium = b.displayMedium.copy(fontFamily = f.display, fontWeight = FontWeight.SemiBold),
        displaySmall = b.displaySmall.copy(fontFamily = f.display, fontWeight = FontWeight.SemiBold),
        headlineLarge = b.headlineLarge.copy(fontFamily = f.display, fontWeight = FontWeight.SemiBold),
        headlineMedium = b.headlineMedium.copy(fontFamily = f.display, fontWeight = FontWeight.SemiBold),
        headlineSmall = b.headlineSmall.copy(fontFamily = f.display, fontWeight = FontWeight.SemiBold),
        titleLarge = b.titleLarge.copy(fontFamily = f.display, fontWeight = FontWeight.SemiBold),
        titleMedium = b.titleMedium.copy(fontFamily = f.body, fontWeight = FontWeight.Bold),
        titleSmall = b.titleSmall.copy(fontFamily = f.body, fontWeight = FontWeight.Bold),
        bodyLarge = b.bodyLarge.copy(fontFamily = f.body),
        bodyMedium = b.bodyMedium.copy(fontFamily = f.body),
        bodySmall = b.bodySmall.copy(fontFamily = f.body),
        labelLarge = b.labelLarge.copy(fontFamily = f.body, fontWeight = FontWeight.Bold),
        labelMedium = b.labelMedium.copy(fontFamily = f.body, fontWeight = FontWeight.Bold),
        labelSmall = b.labelSmall.copy(fontFamily = f.body, fontWeight = FontWeight.Bold),
    )
    val formas = Shapes(
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(f.radioTarjeta),
        extraLarge = RoundedCornerShape(f.radioTarjeta),
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window ?: return@SideEffect
            val ctrl = WindowCompat.getInsetsController(w, view)
            ctrl.isAppearanceLightStatusBars = !p.oscuro && !f.tinta
            ctrl.isAppearanceLightNavigationBars = !p.oscuro
        }
    }

    MaterialTheme(colorScheme = esquema, typography = tipos, shapes = formas) {
        CompositionLocalProvider(LocalLook provides Look(p, f), LocalMov provides m, LocalContentColor provides p.ink) {
            content()
        }
    }
}

@Composable
private fun animarPaleta(d: Paleta, m: Mov): Paleta {
    val s = m.spec<Color>(200, 140)
    val bg by animateColorAsState(d.bg, s, label = "bg")
    val surface by animateColorAsState(d.surface, s, label = "surface")
    val surface2 by animateColorAsState(d.surface2, s, label = "surface2")
    val ink by animateColorAsState(d.ink, s, label = "ink")
    val muted by animateColorAsState(d.muted, s, label = "muted")
    val line by animateColorAsState(d.line, s, label = "line")
    val accent by animateColorAsState(d.accent, s, label = "accent")
    val onAccent by animateColorAsState(d.onAccent, s, label = "onAccent")
    val accentSoft by animateColorAsState(d.accentSoft, s, label = "accentSoft")
    val highlight by animateColorAsState(d.highlight, s, label = "highlight")
    val warm by animateColorAsState(d.warm, s, label = "warm")
    val ok by animateColorAsState(d.ok, s, label = "ok")
    val alert by animateColorAsState(d.alert, s, label = "alert")
    return Paleta(bg, surface, surface2, ink, muted, line, accent, onAccent, accentSoft, highlight, warm, ok, alert, d.oscuro)
}

// ---------------- Componentes ----------------

@Composable
fun borde(): BorderStroke {
    val l = look()
    return if (l.f.tinta) BorderStroke(2.5.dp, l.p.line) else BorderStroke(1.dp, l.p.line)
}

@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    color: Color = look().p.surface,
    contenido: Color = look().p.ink,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val forma = RoundedCornerShape(look().f.radioTarjeta)
    val b = borde()
    if (onClick != null) {
        // Completo: la tarjeta se hunde un poco al presionarla
        val fuente = remember { MutableInteractionSource() }
        val apretada by fuente.collectIsPressedAsState()
        val m = mov()
        val escala by animateFloatAsState(
            if (apretada && m.nivel == NivelMov.COMPLETO) 0.98f else 1f, m.spec(120), label = "presiona",
        )
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().graphicsLayer { scaleX = escala; scaleY = escala },
            shape = forma, color = color, contentColor = contenido, border = b, interactionSource = fuente,
        ) {
            Column(Modifier.padding(20.dp), content = content)
        }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = forma, color = color, contentColor = contenido, border = b) {
            Column(Modifier.padding(20.dp), content = content)
        }
    }
}

@Composable
fun Etiqueta(texto: String, color: Color = look().p.muted, modifier: Modifier = Modifier) {
    Text(
        texto.uppercase(ES),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = look().f.tracking.em),
        color = color,
    )
}

@Composable
fun Boton(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secundario: Boolean = false,
    fondo: Color? = null,
    letra: Color? = null,
) {
    val l = look()
    val forma = RoundedCornerShape(l.f.radioControl)
    if (secundario) {
        val c = letra ?: l.p.ink
        OutlinedButton(
            onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shape = forma,
            border = BorderStroke(if (l.f.tinta) 2.5.dp else 1.5.dp, if (letra != null) c else l.p.line),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = c),
        ) { Text(texto, style = MaterialTheme.typography.labelLarge) }
    } else {
        Button(
            onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shape = forma,
            border = if (l.f.tinta) BorderStroke(2.5.dp, letra ?: l.p.line) else null,
            colors = ButtonDefaults.buttonColors(
                containerColor = fondo ?: l.p.accent, contentColor = letra ?: l.p.onAccent,
                disabledContainerColor = l.p.surface2, disabledContentColor = l.p.muted,
            ),
        ) { Text(texto, style = MaterialTheme.typography.labelLarge) }
    }
}

/** Pastilla seleccionable (duraciones, días, estilos). */
@Composable
fun Pildora(
    texto: String,
    seleccionada: Boolean,
    onClick: () -> Unit,
    color: Color = look().p.ink,
    sobre: Color = look().p.bg,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(100.dp),
        color = if (seleccionada) color else Color.Transparent,
        contentColor = if (seleccionada) sobre else color,
        border = BorderStroke(1.5.dp, color),
    ) {
        Text(texto, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
    }
}

private const val GOTAS =
    "M0 0h390v8c-14 0-16 5-22 5s-6-5-18-5-10 19-22 19-8-19-30-19-24 7-38 7-12-7-30-7-10 24-24 24-12-24-30-24-26 5-44 5-14-5-32-5-12 14-24 14-10-14-30-14-18 3-30 3-8-3-16-3z"

/** Las gotas de tinta que escurren de la barra (Gatitos y Tinta). */
@Composable
fun Gotas(color: Color) {
    val path = remember { PathParser().parsePathString(GOTAS).toPath() }
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        withTransform({ scale(size.width / 390f, size.height / 34f, pivot = Offset.Zero) }) {
            drawPath(path, color)
        }
    }
}

/** Barra de arriba de cada pantalla. En Gatitos y Tinta va en tinta con gotas. */
@Composable
fun Encabezado(
    titulo: String,
    subtitulo: String? = null,
    atras: (() -> Unit)? = null,
    acciones: @Composable RowScope.() -> Unit = {},
) {
    val l = look()
    val fondo = if (l.f.tinta) l.p.highlight else l.p.bg
    val texto = if (l.f.tinta) Color(0xFFFBF7F0) else l.p.ink
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(fondo).statusBarsPadding()
                .padding(start = if (atras != null) 8.dp else 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (atras != null) {
                IconButton(onClick = atras) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás", tint = texto)
                }
            }
            Column(Modifier.weight(1f)) {
                if (subtitulo != null) Etiqueta(subtitulo, texto.copy(alpha = 0.75f))
                Text(
                    if (l.f.mayus) titulo.uppercase(ES) else titulo,
                    style = MaterialTheme.typography.headlineMedium, color = texto,
                )
            }
            CompositionLocalProvider(LocalContentColor provides texto) { acciones() }
        }
        if (l.f.tinta) Gotas(fondo)
    }
}
