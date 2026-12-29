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
    /** El desvío que le propuso, con la indicación al momento. */
    var invitacion by mutableStateOf<Hallazgo?>(null)
    var deEstePaseo by mutableStateOf<List<Hallazgo>>(emptyList())
    var medida by mutableStateOf(Medida.COMPLETO)
    /** El dato corto que está contando entre historias. */
    var breve by mutableStateOf<Hallazgo?>(null)
}

class PaseoService : Service(), SensorEventListener, LocationListener {
    private lateinit var historias: List<HistoriaLocal>
    private lateinit var almacen: Almacen
    private val tareas = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var bloqueo: PowerManager.WakeLock? = null
    private var ultimaBusqueda: Punto? = null
    private var ultimaHistoria: Punto? = null
    private var momentoHistoria = 0L
    private var ultimaInvitacion: Punto? = null
    /** La calle por la que le propuso doblar, hasta que se confirma que fue. */
    private var calleInvitada: String? = null
    private var pendientes: List<Hallazgo> = emptyList()
    private var vias: List<Via> = emptyList()
    private val marcha = Marcha()
    private val invitados = mutableSetOf<String>()
    private var buscando = false
    private var yaBusco = false
    private val turnos = Turnos()
    private var reserva = Compania.Reserva()
    private val consultadas = mutableSetOf<String>()
    private val dichosHoy = linkedSetOf<String>()
    private var minutoRecordatorio = 0L
    private var recordatorios = 0
    private var pasosAnimo = 0
    private var hoyAnimo = 0
    private lateinit var quietud: Quietud
    private var conteo = Conteo(true)
    private val podometro = Podometro()
    /** Pasos por movimiento ya anotados en el día. */
    private var anotados = 0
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
        EnPaseo.medida = almacen.medida
        EnPaseo.pasos = 0; EnPaseo.lugar = null; EnPaseo.aca = null; EnPaseo.historia = null; EnPaseo.deEstePaseo = emptyList(); EnPaseo.invitacion = null; EnPaseo.breve = null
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
                acompanar()
            }
        }
        val gestor = getSystemService(SensorManager::class.java)
        val contador = if (puedeContar()) sensorDePasos() else null
        conteo = Conteo(contador != null && gestor.registerListener(this, contador, SensorManager.SENSOR_DELAY_UI))
        gestor.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { gestor.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        if (ubica) escucharUbicacion()
        salir()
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
        marcha.agregar(p, l.accuracy.toDouble())
        actualizar(p)
        quietud.ubicacion(p, l.accuracy.toDouble(), SystemClock.elapsedRealtime())
        // Sin pasos en todo el paseo puede ser un contador que no anda: ahí alcanza con moverse.
        val pasosDesde = if (EnPaseo.pasos > 0) EnPaseo.pasos - pasosEnUltimoPunto else null
        if (Recorrido.agrega(EnPaseo.camino.lastOrNull(), p, l.accuracy.toDouble(), pasosDesde)) {
            pasosEnUltimoPunto = EnPaseo.pasos
            EnPaseo.camino += p
            if (EnPaseo.camino.size % 10 == 0) almacen.guardar(EnPaseo.recorrido())
        }
        if (Explorar.debeBuscar(ultimaBusqueda, p, l.accuracy.toDouble())) buscar(p, pedida = false)
        contarSiCorresponde(p)
    }

    /** El saludo con los cuidados del día, el sonido de fondo y lo que se cuenta entre historias. */
    private fun salir() {
        Fondo.empezar(this)
        reserva = Compania.Reserva(curiosidades = cargarCuriosidades(this))
        dichosHoy.clear(); consultadas.clear()
        minutoRecordatorio = SystemClock.elapsedRealtime() / 60_000
        hoyAnimo = hoy()
        Voz.decir(this, Cuidado.saludo(tiempo()))
        tareas.launch {
            withContext(Dispatchers.IO) { runCatching { Wikipedia.efemerides(this@PaseoService, java.time.LocalDate.now()) }.getOrNull() }?.let { reserva = reserva.copy(efemerides = it) }
        }
    }
    private fun tiempo() = (almacen.pronostico?.estado(java.time.LocalDateTime.now(), System.currentTimeMillis()) as? EstadoClima.Listo)?.actual
    private fun hoy() = almacen.pasosPorDia()[java.time.LocalDate.now()] ?: 0

    /** Una vez por minuto, si no está hablando: festeja lo caminado, o recuerda el agua, la sombra y el descanso. */
    private fun acompanar() {
        if (Voz.hablando) return
        val hoy = hoy(); val pasos = EnPaseo.pasos; val dias = almacen.pasosPorDia(); val d = java.time.LocalDate.now()
        val animo = Cuidado.animo(pasosAnimo, pasos, hoyAnimo, hoy, Pasos.meta((1L..7L).mapNotNull { dias[d.minusDays(it)] }))
        pasosAnimo = pasos; hoyAnimo = hoy
        if (animo != null && EnPaseo.medida != Medida.JUSTO) { Voz.decir(this, animo); return }
        val minuto = SystemClock.elapsedRealtime() / 60_000; val h = tiempo()
        if (minuto - minutoRecordatorio < Cuidado.cada(h)) return
        minutoRecordatorio = minuto
        // Con lo justo solo interrumpe si el calor o el sol lo piden.
        if (EnPaseo.medida == Medida.JUSTO && Cuidado.cada(h) >= 30) return
        Voz.decir(this, Cuidado.recordatorio(h, recordatorios++))
    }

    /** Junta de antemano a quién recuerdan las calles de alrededor, y más datos de la calle por la que va y del barrio. */
    private fun juntarReserva(p: Punto) {
        val calles = vias.map { v -> v.nombre to v.puntos.minOf { Explorar.metros(it, p) } }.groupBy({ it.first }, { it.second })
            .entries.sortedBy { it.value.min() }.map { it.key }.filter { Compania.clave(it) !in consultadas }.take(20)
        val mia = EnPaseo.lugar?.calle
        tareas.launch {
            if (calles.isNotEmpty()) {
                consultadas += calles.map(Compania::clave)
                val n = withContext(Dispatchers.IO) { runCatching { Wikipedia.nombres(calles) }.getOrNull() }
                if (n == null) consultadas -= calles.map(Compania::clave).toSet() else reserva = reserva.copy(nombres = reserva.nombres + n)
            }
            val temas = listOfNotNull(mia?.let { c -> (reserva.nombres[Compania.clave(c)] ?: (pendientes + EnPaseo.deEstePaseo).firstOrNull { it.tipo == Tipo.CALLE && it.id.startsWith("wiki:") && Guia.misma(it.calle, c) })?.copy(calle = c) },
                (pendientes + EnPaseo.deEstePaseo).firstOrNull { it.tipo == Tipo.ZONA && it.id.startsWith("wiki:") })
            temas.filter { consultadas.add("mas:" + it.id) }.forEach { h ->
                val mas = withContext(Dispatchers.IO) { runCatching { Wikipedia.masDe(h) }.getOrNull() }
                if (mas == null) consultadas -= "mas:" + h.id else reserva = reserva.copy(sigue = mas + reserva.sigue)
            }
        }
    }

    private fun buscar(p: Punto, pedida: Boolean) {
        if (buscando) return
        if (ultimaBusqueda == null) almacen.zonaClima = p
        buscando = true
        ultimaBusqueda = p
        EnPaseo.estado = Busqueda.BUSCANDO
        tareas.launch {
            val contados = almacen.album().map { it.id }.toSet() + dichosHoy
            val r = withContext(Dispatchers.IO) { runCatching { Buscador.buscar(this@PaseoService, historias, p, marcha.rumbo, contados, lejos = pedida) }.getOrNull() }
            buscando = false; yaBusco = true
            if (r == null || !r.huboRed) {
                ultimaBusqueda = null // Para reintentar cuando vuelva la conexión.
                EnPaseo.estado = Busqueda.SIN_RED
                return@launch
            }
            r.lugar?.let { EnPaseo.lugar = it }
            vias = r.vias
            // Lo que ya se conocía y sigue cerca no se pierde por una búsqueda nueva.
            pendientes = (r.hallazgos + pendientes.filter { h -> h.punto?.let { Explorar.metros(it, p) < 400 } == true })
                .distinctBy { it.id }.filter { it.id !in contados }
            // Mientras buscaba siguió caminando: vale dónde está ahora.
            val ahora = EnPaseo.aca ?: p
            EnPaseo.estado = Busqueda.NADA
            actualizar(ahora)
            juntarReserva(ahora)
            if (pedida) contarLoMasCercano() else contarSiCorresponde(ahora)
        }
    }

    private fun aqui(p: Punto) = EnPaseo.lugar.let { Aqui(p, marcha.rumbo, it?.calle, it?.numero) }

    /** Con cada lectura del GPS: por qué calle va, y dónde queda cada cosa desde este punto. */
    private fun actualizar(p: Punto) {
        val antes = EnPaseo.lugar
        Guia.calleEn(p, marcha.rumbo, vias, antes?.calle)?.let { c ->
            if (!Guia.misma(c, antes?.calle)) EnPaseo.lugar = Lugar(c, null, antes?.zonas.orEmpty()) // Dobló: la altura de la otra calle ya no vale.
        }
        val a = aqui(p)
        if (EnPaseo.estado == Busqueda.NADA || EnPaseo.estado == Busqueda.LISTO)
            EnPaseo.estado = if (Guia.deAca(pendientes, a, vias).isEmpty()) Busqueda.NADA else Busqueda.LISTO
        // Siguió de largo o se alejó: la propuesta se retira sin decir nada.
        EnPaseo.invitacion = EnPaseo.invitacion?.let { h ->
            Guia.ubicar(h, a, vias)?.takeIf { it.donde != Donde.ATRAS && it.metros <= 600 }?.let { h.copy(donde = it.frase) }
        }
        EnPaseo.historia?.let { h -> Guia.ubicar(h, a, vias)?.let { u -> if (u.frase != h.donde) EnPaseo.historia = h.copy(donde = u.frase) } }
    }

    /**
     * Sola, la app habla únicamente del lugar por donde va pasando. Lo que falta para llegar no se anuncia, salvo un
     * desvío cuando se juntaron varias cosas: se dice entero, con la esquina cerca, para no tener que mirar el teléfono.
     */
    private fun contarSiCorresponde(p: Punto) {
        // Recién sale: se espera la primera búsqueda antes de contar.
        if (Voz.hablando || buscando && !yaBusco) return
        val a = aqui(p); val cuadra = Guia.cuadra(a, vias)
        val momento = turnos.toca(p, cuadra, EnPaseo.medida)
        val deAca = Guia.deAca(pendientes, a, vias)
        val llego = EnPaseo.invitacion?.let { i -> deAca.firstOrNull { it.id == i.id } }
        if (llego != null) { contar(llego, llego = true); return }
        val propuesta = EnPaseo.invitacion
        if (propuesta != null) calleInvitada?.let { c -> Guia.confirmar(propuesta, c, a, vias) }?.let { calleInvitada = null; Voz.decir(this, it); return }
        if (Guia.puedeContar(ultimaHistoria, p, deAca, (SystemClock.elapsedRealtime() - momentoHistoria) / 1000)) { contar(deAca.first()); return }
        val i = if (EnPaseo.medida == Medida.JUSTO || propuesta != null || ultimaInvitacion?.let { Explorar.metros(it, p) < Guia.METROS_ENTRE_INVITACIONES } == true) null else Guia.invitar(pendientes, a, vias, invitados)
        if (i == null) {
            if (momento == null) return
            // Le toca algo a este tramo: una historia del lugar si queda, y si no, un dato corto.
            deAca.firstOrNull()?.let { contar(it); return }
            val b = Compania.elegir(momento, cuadra, reserva, a, almacen.dichos, dichosHoy) ?: return
            turnos.hecho(p); dichosHoy += b.hallazgo.id; almacen.dichos = almacen.dichos - b.hallazgo.id + b.hallazgo.id
            EnPaseo.breve = b.hallazgo
            Voz.decir(this, b.texto)
            return
        }
        turnos.hecho(p)
        invitados += i.hallazgo.id
        ultimaInvitacion = p; calleInvitada = i.desvio.calle
        EnPaseo.invitacion = i.hallazgo.copy(donde = Guia.ubicar(i.hallazgo, a, vias)?.frase)
        Voz.decir(this, Guia.invitacion(i, a))
    }

    private fun contarLoMasCercano() {
        val a = aqui(EnPaseo.aca ?: return)
        (Guia.deAca(pendientes, a, vias).firstOrNull() ?: Guia.alrededor(pendientes, a, vias).firstOrNull()?.first)?.let(::contar)
            ?: run { EnPaseo.estado = Busqueda.NADA }
    }

    private fun contar(h: Hallazgo, llego: Boolean = false) {
        val p = EnPaseo.aca ?: return
        val a = aqui(p)
        val frase = Guia.presentar(h, a, vias)
        pendientes = pendientes.filter { it.id != h.id }
        if (pendientes.isEmpty()) EnPaseo.estado = Busqueda.NADA
        ultimaHistoria = p; momentoHistoria = SystemClock.elapsedRealtime(); turnos.hecho(p); EnPaseo.breve = null
        dichosHoy += h.id; almacen.dichos = almacen.dichos - h.id + h.id
        // En el álbum queda la dirección: "a su derecha" solo tiene sentido en el momento.
        val direccion = if (h.tipo == Tipo.ZONA) null else (h.calle ?: a.calle)?.let { Guia.direccion(it, h.altura) }
        val guardado = h.copy(punto = h.punto ?: p, donde = direccion)
        almacen.guardar(guardado)
        EnPaseo.deEstePaseo = listOf(guardado) + EnPaseo.deEstePaseo
        EnPaseo.historia = guardado.copy(donde = Guia.ubicar(h, a, vias)?.frase ?: direccion)
        if (EnPaseo.invitacion?.id == h.id) EnPaseo.invitacion = null
        getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
        Voz.decir(this, if (llego) "Llegó. $frase. Si quiere, pare unos minutos y escuche. ${h.texto}" else "$frase. ${h.texto}")
    }

    /** Botón "¿Qué hay por acá?": lo que quede por contar, o una búsqueda nueva. */
    private fun preguntar() {
        val p = EnPaseo.aca
        if (p == null) { EnPaseo.estado = if (tiene(Manifest.permission.ACCESS_FINE_LOCATION)) Busqueda.ESPERANDO_GPS else Busqueda.SIN_UBICACION; return }
        val a = aqui(p)
        if (Guia.deAca(pendientes, a, vias).isNotEmpty() || Guia.alrededor(pendientes, a, vias).isNotEmpty()) contarLoMasCercano() else buscar(p, pedida = true)
    }

    override fun onProviderEnabled(p: String) { if (EnPaseo.estado == Busqueda.SIN_UBICACION) EnPaseo.estado = Busqueda.ESPERANDO_GPS }
    override fun onProviderDisabled(p: String) {
        if (!LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))) EnPaseo.estado = Busqueda.SIN_UBICACION
    }
    @Deprecated("Lo invocan versiones anteriores a Android 10") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) = Unit

    override fun onSensorChanged(e: SensorEvent) {
        val n = if (e.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val golpes = podometro.agregar(e.timestamp / 1_000_000, e.values[0], e.values[1], e.values[2])
            if (golpes == 0) return
            conteo.movimiento(golpes).also { if (it > 0) { almacen.sumar(it); anotados += it } }
        } else {
            val lectura = e.values[0].toLong()
            almacen.registrar(lectura)
            conteo.contador(lectura).also {
                if (conteo.confiable) { // Despertó: trae también los que se habían contado por movimiento.
                    getSystemService(SensorManager::class.java).let { g -> g.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { a -> g.unregisterListener(this, a) } }
                    if (anotados > 0) { almacen.sumar(-anotados); anotados = 0 }
                }
            }
        }
        EnPaseo.pasos = conteo.total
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
        Fondo.terminar(this)
        if (EnPaseo.camino.size > 1) almacen.guardar(cierre ?: EnPaseo.recorrido())
        bloqueo?.takeIf { it.isHeld }?.release()
        EnPaseo.activo = false
        super.onDestroy()
    }

    companion object {
        private const val PREGUNTAR = "preguntar"
        fun preguntar(c: Context) { if (EnPaseo.activo) c.startService(Intent(c, PaseoService::class.java).setAction(PREGUNTAR)) }
        /** Cambia en el momento y lo dice en voz alta, para no tener que leer. */
        fun medir(c: Context, m: Medida) {
            Almacen(c).medida = m; EnPaseo.medida = m
            if (m == Medida.JUSTO) { EnPaseo.breve = null; EnPaseo.invitacion = null }
            Voz.decir(c, m.aviso)
        }
        fun empezar(c: Context) = ContextCompat.startForegroundService(c, Intent(c, PaseoService::class.java))
        fun terminar(c: Context) { c.stopService(Intent(c, PaseoService::class.java)) }
    }
}
