package io.github.airktcher27.umbral

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build

class UmbralApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Almacen.iniciar(this)
        Avisos.canal(this)
    }
}

/** El aviso fijo «Estudio · hasta 12:00» con el botón Salir. */
object Avisos {
    private const val CANAL = "modo"
    private const val ID = 1

    fun canal(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Modo activo", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) }
        )
    }

    /** El aviso del servicio: muestra el modo activo o «Listo». También es el aviso de primer plano. */
    fun construir(ctx: Context, a: Activo?): Notification {
        val bandera = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val abrir = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), bandera)
        val b = Notification.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_umbral)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(abrir)
        if (a == null) {
            b.setContentTitle("Umbral").setContentText("Listo · ningún modo activo")
        } else {
            val hasta = when {
                a.hasta == null -> "Sin límite"
                a.manual -> "Hasta las ${Tiempo.hora(ctx, a.hasta)}"
                else -> "Por horario, hasta las ${Tiempo.hora(ctx, a.hasta)}"
            }
            val salir = PendingIntent.getActivity(ctx, 1, AccionActivity.salir(ctx), bandera)
            b.setContentTitle(a.modo.nombre)
                .setContentText(if (a.modo.bloquea) "$hasta · bloqueo activo" else hasta)
                .addAction(Notification.Action.Builder(Icon.createWithResource(ctx, R.drawable.ic_umbral), "Salir", salir).build())
        }
        return b.build()
    }

    fun actualizar(ctx: Context, a: Activo?) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val servicio = ServicioBloqueo.enPrimerPlano
        if (a == null && !servicio) {
            nm.cancel(ID)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        nm.notify(ID, construir(ctx, a))
    }

    const val ID_AVISO = ID
}
