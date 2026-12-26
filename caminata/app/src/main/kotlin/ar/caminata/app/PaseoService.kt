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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import ar.caminata.nucleo.*
import kotlinx.coroutines.*
import java.util.Locale

enum class Busqueda { SIN_UBICACION, ESPERANDO_GPS, BUSCANDO, LISTO, NADA, SIN_RED }

/** Lo que las pantallas observan mientras dura el paseo. */
object EnPaseo {
    var activo by mutableStateOf(false)
    var pasos by mutableIntStateOf(0)
    var inicio by mutableLongStateOf(0L)
    var camino by mutableStateOf<List<Punto>>(emptyList())
    /** El paseo que se cerró solo, para mostrar el resumen al volver a la app. */
    var cerradoSolo by mutableStateOf<Recorrido?>(null)
    fun recorrido(fin: Long = System.currentTimeMillis()) = Recorrido(inicio, pasos, ((fin - inicio) / 60_000).toInt().coerceAtLeast(0), camino)
    var estado by mutableStateOf(Busqueda.ESPERANDO_GPS)
    var lugar by mutableStateOf<Lugar?>(null)
    var aca by mutableStateOf<Punto?>(null)
    var historia by mutableStateOf<Hallazgo?>(null)
    var deEstePaseo by mutableStateOf<List<Hallazgo>>(emptyList())
}

object Voz {
    private const val SIGUE = "sigue"
    private const val FIN = "fin"
    private var motor: TextToSpeech? = null
    private var lista = false
    private var pendientes: List<String> = emptyList()
    var hablando by mutableStateOf(false)
        private set
    /** false si el teléfono no tiene voz en español: queda el texto en pantalla. */
    var disponible by mutableStateOf(true)
        private set

    fun decir(contexto: Context, texto: String) = decir(contexto, listOf(texto))

    /** Dice todos los textos seguidos, con una pausa entre uno y otro. */
    fun decir(contexto: Context, textos: List<String>) {
        if (textos.isEmpty()) return
        pendientes = textos
        if (lista) { hablar(); return }
        if (motor != null) return // Se está preparando: hablará al terminar.
        motor = TextToSpeech(contexto.applicationContext) { estado ->
            val m = motor
            val idioma = if (estado == TextToSpeech.SUCCESS && m != null)
                listOf(Locale("es", "AR"), Locale("es", "US"), Locale("es", "ES")).firstOrNull { m.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
            else null
            disponible = idioma != null
            if (idioma == null) { m?.shutdown(); motor = null; pendientes = emptyList(); return@TextToSpeech }
            m!!.setSpeechRate(0.88f)
            m.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { hablando = true }
                override fun onDone(id: String?) { if (id == FIN) hablando = false }
                @Deprecated("Obligatorio en la clase base") override fun onError(id: String?) { hablando = false }
            })
            lista = true
            hablar()
        }
    }

    private fun hablar() {
        val m = motor ?: return
        val textos = pendientes
        pendientes = emptyList()
        if (textos.isEmpty()) return
        m.stop()
        hablando = true
        textos.forEachIndexed { i, t ->
            val ultimo = i == textos.lastIndex
            m.speak(t, TextToSpeech.QUEUE_ADD, null, if (ultimo) FIN else SIGUE)
            if (!ultimo) m.playSilentUtterance(1_200, TextToSpeech.QUEUE_ADD, SIGUE)
        }
    }

    fun callar() { pendientes = emptyList(); motor?.stop(); hablando = false }
}

class PaseoService : Service(), SensorEventListener, LocationListener {
    private lateinit var historias: List<HistoriaLocal>
    private lateinit var almacen: Almacen
    private val tareas = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var bloqueo: PowerManager.WakeLock? = null
    private var ultimaBusqueda: Punto? = null
    private var ultimaHistoria: Punto? = null
    private var pendientes: List<Hallazgo> = emptyList()
    private var buscando = false
    private lateinit var quietud: Quietud
    private var cuentaPasos = false
    private var cierre: Recorrido? = null
    private var pasosEnUltimoPunto = 0

    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (EnPaseo.activo) {
            if (i?.action == PREGUNTAR) preguntar()
            return START_NOT_STICKY
        }
        val ubica = tiene(Manifest.permission.ACCESS_FINE_LOCATION)
        val tipo = when {
            Build.VERSION.SDK_INT < 29 -> 0
            ubica -> ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            Build.VERSION.SDK_INT >= 34 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE
        }
        ServiceCompat.startForeground(this, 1, aviso(), tipo)
        almacen = Almacen(this)
        historias = cargarHistorias(this)
        EnPaseo.pasos = 0; EnPaseo.lugar = null; EnPaseo.aca = null; EnPaseo.historia = null; EnPaseo.deEstePaseo = emptyList()
        EnPaseo.camino = emptyList(); EnPaseo.inicio = System.currentTimeMillis()
        EnPaseo.estado = if (ubica) Busqueda.ESPERANDO_GPS else Busqueda.SIN_UBICACION
        EnPaseo.activo = true
        bloqueo = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "caminata:paseo").apply { setReferenceCounted(false) }
        EnPaseo.cerradoSolo = null
        quietud = Quietud(SystemClock.elapsedRealtime())
        tareas.launch {
            while (true) {
                bloqueo?.acquire(5 * 60_000L) // Se renueva mientras dure el paseo.
                delay(60_000)
                if (quietud.termino(SystemClock.elapsedRealtime())) { cerrarSolo(); break }
            }
        }
        if (puedeContar()) sensorDePasos()?.let {
            getSystemService(SensorManager::class.java).registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        if (ubica) escucharUbicacion()
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission") // Se llama solo con el permiso concedido.
    private fun escucharUbicacion() {
        val gestor = getSystemService(LocationManager::class.java)
        if (!LocationManagerCompat.isLocationEnabled(gestor)) EnPaseo.estado = Busqueda.SIN_UBICACION
        val otro = if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else LocationManager.NETWORK_PROVIDER
        listOf(LocationManager.GPS_PROVIDER, otro).filter { it in gestor.allProviders }.forEach {
            gestor.requestLocationUpdates(it, 5_000, 0f, this, Looper.getMainLooper())
        }
    }

    override fun onLocationChanged(l: Location) {
        if (!l.hasAccuracy() || l.accuracy > Explorar.PRECISION_MAXIMA) return
        val p = Punto(l.latitude, l.longitude)
        EnPaseo.aca = p
        quietud.ubicacion(p, l.accuracy.toDouble(), SystemClock.elapsedRealtime())
        // Sin pasos en todo el paseo puede ser un contador que no anda: ahí alcanza con moverse.
        val pasosDesde = if (cuentaPasos) EnPaseo.pasos - pasosEnUltimoPunto else null
        if (Recorrido.agrega(EnPaseo.camino.lastOrNull(), p, l.accuracy.toDouble(), pasosDesde)) {
            pasosEnUltimoPunto = EnPaseo.pasos
            EnPaseo.camino += p
            if (EnPaseo.camino.size % 10 == 0) almacen.guardar(EnPaseo.recorrido())
        }
        if (Explorar.debeBuscar(ultimaBusqueda, p, l.accuracy.toDouble())) buscar(p, pedida = false)
        else contarSiCorresponde(p)
    }

    private fun buscar(p: Punto, pedida: Boolean) {
        if (buscando) return
        if (ultimaBusqueda == null) almacen.zonaClima = p
        buscando = true
        ultimaBusqueda = p
        EnPaseo.estado = Busqueda.BUSCANDO
        tareas.launch {
            val contados = almacen.album().map { it.id }.toSet()
            val r = withContext(Dispatchers.IO) { runCatching { Buscador.buscar(this@PaseoService, historias, p, contados) }.getOrNull() }
            buscando = false
            if (r == null || !r.huboRed) {
                ultimaBusqueda = null // Para reintentar cuando vuelva la conexión.
                EnPaseo.estado = Busqueda.SIN_RED
                return@launch
            }
            r.lugar?.let { EnPaseo.lugar = it }
            pendientes = r.hallazgos
            EnPaseo.estado = if (pendientes.isEmpty()) Busqueda.NADA else Busqueda.LISTO
            if (pedida) contar() else contarSiCorresponde(p)
        }
    }

    /**
     * Sola, la app cuenta algo cada tanto y nunca se interrumpe a sí misma. Una historia abierta en pantalla
     * no frena la siguiente: el teléfono suele ir en el bolsillo.
     */
    private fun contarSiCorresponde(p: Punto) {
        if (!Voz.hablando && Explorar.puedeContar(ultimaHistoria, p)) contar()
    }

    private fun contar() {
        val h = (pendientes.firstOrNull() ?: return).let { it.copy(punto = it.punto ?: EnPaseo.aca) }
        pendientes = pendientes.drop(1)
        if (pendientes.isEmpty()) EnPaseo.estado = Busqueda.NADA
        ultimaHistoria = EnPaseo.aca
        almacen.guardar(h)
        EnPaseo.deEstePaseo = listOf(h) + EnPaseo.deEstePaseo
        EnPaseo.historia = h
        getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
        Voz.decir(this, listOfNotNull(Explorar.lejania(h.metros), h.titulo, h.texto).joinToString(". "))
    }

    /** Botón "¿Qué hay por acá?": lo que quede por contar, o una búsqueda nueva. */
    private fun preguntar() {
        val p = EnPaseo.aca
        if (p == null) { EnPaseo.estado = if (tiene(Manifest.permission.ACCESS_FINE_LOCATION)) Busqueda.ESPERANDO_GPS else Busqueda.SIN_UBICACION; return }
        if (pendientes.isNotEmpty()) contar() else buscar(p, pedida = true)
    }

    override fun onProviderEnabled(p: String) { if (EnPaseo.estado == Busqueda.SIN_UBICACION) EnPaseo.estado = Busqueda.ESPERANDO_GPS }
    override fun onProviderDisabled(p: String) {
        if (!LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))) EnPaseo.estado = Busqueda.SIN_UBICACION
    }
    @Deprecated("Lo invocan versiones anteriores a Android 10") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) = Unit

    override fun onSensorChanged(e: SensorEvent) {
        val n = almacen.registrar(e.values[0].toLong())
        EnPaseo.pasos += n
        if (n > 0) cuentaPasos = true
        quietud.pasos(n, SystemClock.elapsedRealtime())
    }

    /** Nadie se movió en media hora: se guarda el paseo hasta donde caminó y se apaga el GPS. */
    private fun cerrarSolo() {
        val quieto = SystemClock.elapsedRealtime() - quietud.ultimoMovimiento
        val r = EnPaseo.recorrido(System.currentTimeMillis() - quieto)
        cierre = r
        EnPaseo.cerradoSolo = r
        if (Build.VERSION.SDK_INT < 33 || tiene(Manifest.permission.POST_NOTIFICATIONS)) getSystemService(NotificationManager::class.java).notify(
            2, notificacion("Terminamos su paseo", "Hace un rato que no se mueve. Quedó guardado.").setAutoCancel(true).build(),
        )
        stopSelf()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit

    private fun aviso() = notificacion("Está caminando", "Le contamos lo que hay en el camino.").setOngoing(true).build()

    private fun notificacion(titulo: String, texto: String): NotificationCompat.Builder {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("paseo", "Paseo en curso", NotificationManager.IMPORTANCE_LOW))
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "paseo").setSmallIcon(R.drawable.icono_frente)
            .setContentTitle(titulo).setContentText(texto).setContentIntent(abrir)
    }

    override fun onDestroy() {
        getSystemService(SensorManager::class.java).unregisterListener(this)
        getSystemService(LocationManager::class.java).removeUpdates(this)
        tareas.cancel()
        if (EnPaseo.camino.size > 1) almacen.guardar(cierre ?: EnPaseo.recorrido())
        bloqueo?.takeIf { it.isHeld }?.release()
        EnPaseo.activo = false
        super.onDestroy()
    }

    companion object {
        private const val PREGUNTAR = "preguntar"
        fun preguntar(c: Context) { if (EnPaseo.activo) c.startService(Intent(c, PaseoService::class.java).setAction(PREGUNTAR)) }
        fun empezar(c: Context) = ContextCompat.startForegroundService(c, Intent(c, PaseoService::class.java))
        fun terminar(c: Context) { c.stopService(Intent(c, PaseoService::class.java)) }
    }
}
