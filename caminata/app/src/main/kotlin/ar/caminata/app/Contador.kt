package ar.caminata.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.*
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

fun Context.tiene(permiso: String) = ContextCompat.checkSelfPermission(this, permiso) == PackageManager.PERMISSION_GRANTED
fun Context.puedeContar() = Build.VERSION.SDK_INT < 29 || tiene(Manifest.permission.ACTIVITY_RECOGNITION)
fun Context.sensorDePasos(): Sensor? =
    getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

/** Dónde estuvo el teléfono hace poco, si ya hay permiso. No enciende el GPS: solo lee lo último que se supo. */
@android.annotation.SuppressLint("MissingPermission")
fun Context.ultimaZona(): ar.caminata.nucleo.Punto? = runCatching {
    if (!tiene(Manifest.permission.ACCESS_COARSE_LOCATION)) return null
    val g = getSystemService(android.location.LocationManager::class.java)
    g.getProviders(true).mapNotNull(g::getLastKnownLocation).maxByOrNull { it.time }
        ?.takeIf { System.currentTimeMillis() - it.time < 24 * 60 * 60_000L }?.let { ar.caminata.nucleo.Punto(it.latitude, it.longitude) }
}.getOrNull()

/** Lee una vez el contador que el teléfono lleva por su cuenta. */
suspend fun leerContador(contexto: Context): Long? {
    if (!contexto.puedeContar()) return null
    val sensor = contexto.sensorDePasos() ?: return null
    val gestor = contexto.getSystemService(SensorManager::class.java)
    return withTimeoutOrNull(5_000) {
        suspendCancellableCoroutine { cont ->
            val oyente = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    gestor.unregisterListener(this)
                    if (cont.isActive) cont.resume(e.values[0].toLong())
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
            }
            gestor.registerListener(oyente, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            cont.invokeOnCancellation { gestor.unregisterListener(oyente) }
        }
    }
}

/** Anota los pasos del día aunque la app esté cerrada. */
class ContadorWorker(contexto: Context, p: WorkerParameters) : CoroutineWorker(contexto, p) {
    override suspend fun doWork(): Result {
        leerContador(applicationContext)?.let { Almacen(applicationContext).registrar(it) }
        return Result.success()
    }
    companion object {
        fun programar(contexto: Context) = WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(
            "contador", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ContadorWorker>(15, TimeUnit.MINUTES).build(),
        )
    }
}
