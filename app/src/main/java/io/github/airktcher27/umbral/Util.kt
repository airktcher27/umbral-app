package io.github.airktcher27.umbral

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

val ES: Locale = Locale.forLanguageTag("es-CO")

/** Apps instaladas que se pueden abrir (las únicas que tiene sentido bloquear). */
object Apps {
    private val etiquetas = HashMap<String, String>()
    private val iconos = HashMap<String, ImageBitmap?>()

    fun instaladas(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != ctx.packageName }
            .onEach { etiquetas[it.first] = it.second }
            .sortedBy { it.second.lowercase(ES) }
    }

    /** Apps marcadas como juego por Android (categoría «Juegos»). */
    fun juegos(ctx: Context): Set<String> = runCatching {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(i, 0).map { it.activityInfo.applicationInfo }
            .filter { it.category == android.content.pm.ApplicationInfo.CATEGORY_GAME }
            .map { it.packageName }.filter { it != ctx.packageName }.toSet()
    }.getOrDefault(emptySet())

    fun instaladasSet(ctx: Context): Set<String> = runCatching { instaladas(ctx).map { it.first }.toSet() }.getOrDefault(emptySet())

    fun etiqueta(ctx: Context, paquete: String): String = etiquetas.getOrPut(paquete) {
        runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(paquete, 0)).toString()
        }.getOrDefault(paquete)
    }

    fun icono(ctx: Context, paquete: String): ImageBitmap? = iconos.getOrPut(paquete) {
        runCatching { ctx.packageManager.getApplicationIcon(paquete).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }

    fun abrir(ctx: Context, paquete: String) {
        val i = ctx.packageManager.getLaunchIntentForPackage(paquete) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    }

    @Suppress("unused")
    fun existe(ctx: Context, paquete: String) = runCatching {
        ctx.packageManager.getPackageInfo(paquete, PackageManager.GET_META_DATA); true
    }.getOrDefault(false)
}

object Web {
    /** "https://m.YouTube.com/watch?v=…" → "youtube.com". null si no parece un dominio. */
    fun dominioDe(texto: String): String? {
        var s = texto.trim().lowercase(Locale.ROOT)
        if (s.isEmpty() || s.contains(' ')) return null
        s = s.removePrefix("https://").removePrefix("http://")
        val corte = s.indexOfFirst { it == '/' || it == '?' || it == '#' || it == ':' }
        if (corte >= 0) s = s.substring(0, corte)
        s = s.removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
        return if (s.contains('.') && !s.startsWith('.') && !s.endsWith('.')) s else null
    }

    /** Bloquear "youtube.com" también bloquea "music.youtube.com". */
    fun coincide(host: String, sitio: String) = host == sitio || host.endsWith(".$sitio")
}

object Tiempo {
    fun hora(ctx: Context, ms: Long): String = android.text.format.DateFormat.getTimeFormat(ctx).format(Date(ms))

    fun hhmm(minutoDelDia: Int) = String.format(Locale.ROOT, "%02d:%02d", minutoDelDia / 60, minutoDelDia % 60)

    fun duracion(minutos: Long): String = when {
        minutos < 60 -> "$minutos min"
        minutos % 60 == 0L -> "${minutos / 60} h"
        else -> "${minutos / 60} h ${minutos % 60} min"
    }

    fun fechaLarga(ms: Long): String =
        DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun diaCorto(ms: Long): String =
        DateTimeFormatter.ofPattern("EEEE d", ES).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    private val LETRAS = listOf("L", "M", "X", "J", "V", "S", "D")
    fun letra(dia: Int) = LETRAS[dia - 1]

    fun horario(h: Horario): String {
        val dias = when {
            h.dias.size == 7 -> "Todos los días"
            h.dias == setOf(1, 2, 3, 4, 5) -> "Lunes a viernes"
            h.dias == setOf(6, 7) -> "Fines de semana"
            else -> h.dias.sorted().joinToString(" ") { letra(it) }
        }
        val siguiente = if (h.fin < h.inicio) " (día siguiente)" else ""
        return "$dias · ${hhmm(h.inicio)}–${hhmm(h.fin)}$siguiente"
    }
}

object Bateria {
    fun sinRestricciones(ctx: Context): Boolean =
        ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    @android.annotation.SuppressLint("BatteryLife")
    fun pedir(ctx: Context) {
        val directo = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${ctx.packageName}"))
        runCatching { ctx.startActivity(directo) }.onFailure {
            runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))) }
        }
    }
}
