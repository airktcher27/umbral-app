package io.github.airktcher27.umbral

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb

/** Widget de la pantalla de inicio: modo activo, dos botones de modo y Salir. */
class WidgetUmbral : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Almacen.iniciar(ctx)
        mgr.updateAppWidget(ids, vista(ctx))
    }

    companion object {
        fun actualizar(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, WidgetUmbral::class.java))
            if (ids.isNotEmpty()) mgr.updateAppWidget(ids, vista(ctx))
        }

        private fun vista(ctx: Context): RemoteViews {
            val e = Almacen.actual
            val a = Motor.activo(e)
            val oscuro = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val p = Apariencia.paleta(e.ajustes, oscuro)
            val bandera = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val v = RemoteViews(ctx.packageName, R.layout.widget)

            v.setInt(R.id.raiz, "setBackgroundColor", p.surface.toArgb())
            v.setTextColor(R.id.etiqueta, p.muted.toArgb())
            v.setTextViewText(R.id.estado, a?.modo?.nombre ?: "Sin modo")
            v.setTextColor(R.id.estado, p.ink.toArgb())
            v.setTextViewText(
                R.id.detalle,
                when {
                    a == null -> "Toca un modo para empezar"
                    a.hasta == null -> "Sin límite"
                    else -> "Hasta las ${Tiempo.hora(ctx, a.hasta)}"
                }
            )
            v.setTextColor(R.id.detalle, p.muted.toArgb())
            v.setOnClickPendingIntent(R.id.raiz, PendingIntent.getActivity(ctx, 9, Intent(ctx, MainActivity::class.java), bandera))

            val botones = listOf(R.id.boton1, R.id.boton2)
            botones.forEachIndexed { i, id ->
                val m = e.modos.getOrNull(i)
                if (m == null) {
                    v.setViewVisibility(id, View.GONE)
                } else {
                    val activo = a?.modo?.id == m.id
                    v.setViewVisibility(id, View.VISIBLE)
                    v.setTextViewText(id, m.nombre)
                    v.setInt(id, "setBackgroundColor", (if (activo) p.accent else p.surface2).toArgb())
                    v.setTextColor(id, (if (activo) p.onAccent else p.ink).toArgb())
                    v.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, 10 + i, AccionActivity.activar(ctx, m.id), bandera))
                }
            }
            if (a == null) {
                v.setViewVisibility(R.id.salir, View.GONE)
            } else {
                v.setViewVisibility(R.id.salir, View.VISIBLE)
                v.setInt(R.id.salir, "setBackgroundColor", p.surface2.toArgb())
                v.setTextColor(R.id.salir, p.alert.toArgb())
                v.setOnClickPendingIntent(R.id.salir, PendingIntent.getActivity(ctx, 19, AccionActivity.salir(ctx), bandera))
            }
            return v
        }
    }
}

/** Mosaico de ajustes rápidos: enciende el primer modo con bloqueo; si ya hay uno, pide salir (con freno). */
class TileUmbral : TileService() {
    override fun onStartListening() {
        Almacen.iniciar(this)
        pintar()
    }

    private fun pintar() {
        val t = qsTile ?: return
        val a = Motor.activo(Almacen.actual)
        t.state = if (a != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = a?.modo?.nombre ?: "Umbral"
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (a == null) "Toca para empezar" else "Toca para salir"
        t.updateTile()
    }

    override fun onClick() {
        Almacen.iniciar(this)
        val e = Almacen.actual
        val a = Motor.activo(e)
        if (a == null) {
            val m = e.modos.firstOrNull { it.bloquea } ?: e.modos.firstOrNull() ?: return
            Motor.activar(this, m.id, null)
            pintar()
            return
        }
        val i = AccionActivity.salir(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 20, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }

    companion object {
        fun pedirActualizar(ctx: Context) {
            runCatching { requestListeningState(ctx, ComponentName(ctx, TileUmbral::class.java)) }
        }
    }
}
