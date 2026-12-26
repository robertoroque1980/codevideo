package ar.caminata.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.*
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import ar.caminata.nucleo.*
import java.util.Locale

/** Lo que las pantallas observan mientras dura el paseo. */
object EnPaseo {
    /** Pasos mínimos entre dos paradas para avisar "Ya llegué" a mano, si el GPS falla. */
    const val PASOS_ENTRE_PARADAS = 150

    var activo by mutableStateOf(false)
    var pasos by mutableIntStateOf(0)
    var pasosUltimaParada by mutableIntStateOf(0)
    var historia by mutableStateOf<Parada?>(null)
    var cambios by mutableIntStateOf(0)

    fun faltanPasos() = (PASOS_ENTRE_PARADAS - (pasos - pasosUltimaParada)).coerceAtLeast(0)

    fun desbloquear(contexto: Context, parada: Parada) {
        val almacen = Almacen(contexto)
        almacen.visitadas = almacen.visitadas + parada.id
        pasosUltimaParada = pasos
        historia = parada
        cambios++
        contexto.getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
        Voz.decir(contexto, "Llegó a: ${parada.nombre}. ${parada.historia}")
    }
}

object Voz {
    private var motor: TextToSpeech? = null
    private var lista = false
    private var pendiente: String? = null
    var hablando by mutableStateOf(false)
        private set
    /** false si el teléfono no tiene voz en español: queda el texto en pantalla. */
    var disponible by mutableStateOf(true)
        private set

    fun decir(contexto: Context, texto: String) {
        pendiente = texto
        if (motor == null) {
            motor = TextToSpeech(contexto.applicationContext) { estado ->
                val m = motor
                val idioma = if (estado == TextToSpeech.SUCCESS && m != null)
                    listOf(Locale("es", "AR"), Locale("es", "US"), Locale("es", "ES")).firstOrNull { m.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
                else null
                disponible = idioma != null
                if (idioma == null) { m?.shutdown(); motor = null; pendiente = null; return@TextToSpeech }
                m!!.setSpeechRate(0.88f)
                m.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { hablando = true }
                    override fun onDone(id: String?) { hablando = false }
                    @Deprecated("Obligatorio en la clase base") override fun onError(id: String?) { hablando = false }
                })
                lista = true
                pendiente?.let(::hablar)
            }
        } else if (lista) hablar(texto)
    }
    private fun hablar(texto: String) { pendiente = null; motor?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "historia") }
    fun callar() { pendiente = null; motor?.stop(); hablando = false }
}

class PaseoService : Service(), SensorEventListener, LocationListener {
    private lateinit var paradas: List<Parada>
    private var bloqueo: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (EnPaseo.activo) return START_NOT_STICKY
        val ubica = tiene(Manifest.permission.ACCESS_FINE_LOCATION)
        val tipo = when {
            Build.VERSION.SDK_INT < 29 -> 0
            ubica -> ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            Build.VERSION.SDK_INT >= 34 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE
        }
        ServiceCompat.startForeground(this, 1, aviso(), tipo)
        paradas = cargarPaseo(this).paradas
        EnPaseo.pasos = 0
        EnPaseo.pasosUltimaParada = 0
        EnPaseo.activo = true
        bloqueo = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "caminata:paseo").apply { acquire(3 * 60 * 60 * 1000L) }
        if (puedeContar()) sensorDePasos()?.let {
            getSystemService(SensorManager::class.java).registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        if (ubica) escucharUbicacion()
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission") // Se llama solo con el permiso concedido.
    private fun escucharUbicacion() {
        val gestor = getSystemService(LocationManager::class.java)
        if (LocationManager.GPS_PROVIDER in gestor.allProviders)
            gestor.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5_000, 5f, this)
    }

    override fun onLocationChanged(l: Location) {
        if (!l.hasAccuracy() || EnPaseo.historia != null || Voz.hablando) return
        Recorrido.llegada(Punto(l.latitude, l.longitude), l.accuracy.toDouble(), paradas, Almacen(this).visitadas)
            ?.let { EnPaseo.desbloquear(this, it) }
    }
    override fun onProviderEnabled(p: String) = Unit
    override fun onProviderDisabled(p: String) = Unit
    @Deprecated("Lo invocan versiones anteriores a Android 10") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) = Unit

    override fun onSensorChanged(e: SensorEvent) { EnPaseo.pasos += Almacen(this).registrar(e.values[0].toLong()) }
    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit

    private fun aviso(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("paseo", "Paseo en curso", NotificationManager.IMPORTANCE_LOW))
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "paseo").setSmallIcon(R.drawable.icono_frente)
            .setContentTitle("Está caminando").setContentText("Le avisamos al llegar a cada lugar.")
            .setContentIntent(abrir).setOngoing(true).build()
    }

    override fun onDestroy() {
        getSystemService(SensorManager::class.java).unregisterListener(this)
        getSystemService(LocationManager::class.java).removeUpdates(this)
        bloqueo?.takeIf { it.isHeld }?.release()
        EnPaseo.activo = false
        super.onDestroy()
    }

    companion object {
        fun empezar(c: Context) = ContextCompat.startForegroundService(c, Intent(c, PaseoService::class.java))
        fun terminar(c: Context) { c.stopService(Intent(c, PaseoService::class.java)) }
    }
}
