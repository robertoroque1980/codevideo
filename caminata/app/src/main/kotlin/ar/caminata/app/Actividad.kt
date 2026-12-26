package ar.caminata.app

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Android avisa cuando la persona sube a un vehículo o a una bicicleta, incluso con la app cerrada. */
class ActividadReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val ultima = ActivityTransitionResult.extractResult(i)?.transitionEvents?.lastOrNull() ?: return
        val sube = ultima.activityType in VEHICULOS && ultima.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER
        val espera = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val almacen = Almacen(c)
                // Primero se cierra el tramo anterior: los pasos previos valen, los del viaje no.
                if (!EnPaseo.activo) leerContador(c)?.let { almacen.registrar(it) }
                almacen.vehiculoDesde = if (sube) System.currentTimeMillis() else 0
            } finally { espera.finish() }
        }
    }

    companion object {
        private val VEHICULOS = setOf(DetectedActivity.IN_VEHICLE, DetectedActivity.ON_BICYCLE)

        @SuppressLint("MissingPermission") // Se comprueba con puedeContar().
        fun registrar(c: Context) {
            if (!c.puedeContar()) return
            fun t(a: Int, tipo: Int) = ActivityTransition.Builder().setActivityType(a).setActivityTransition(tipo).build()
            val pedido = ActivityTransitionRequest(
                VEHICULOS.flatMap { listOf(t(it, ActivityTransition.ACTIVITY_TRANSITION_ENTER), t(it, ActivityTransition.ACTIVITY_TRANSITION_EXIT)) } +
                    t(DetectedActivity.WALKING, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
            )
            val aviso = PendingIntent.getBroadcast(
                c, 7, Intent(c, ActividadReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
            )
            // Sin servicios de Google no hay aviso: queda la detección por velocidad durante el paseo.
            runCatching { ActivityRecognition.getClient(c).requestActivityTransitionUpdates(pedido, aviso) }
        }
    }
}
