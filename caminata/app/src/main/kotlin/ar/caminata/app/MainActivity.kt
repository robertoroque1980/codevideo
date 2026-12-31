package ar.caminata.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import ar.caminata.nucleo.Hallazgo
import ar.caminata.nucleo.Recorrido
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        ContadorWorker.programar(this)
        setContent { App() }
    }
}

@Composable
private fun App() {
    val contexto = LocalContext.current
    val almacen = remember { Almacen(contexto) }
    var bienvenida by remember { mutableStateOf(!almacen.bienvenidaVista) }
    var registro by remember { mutableStateOf(Registro.activo && !almacen.registroVisto) }
    var solapa by rememberSaveableSolapa()
    var enCamino by remember { mutableStateOf(EnPaseo.activo) }
    var pasos by remember { mutableStateOf(almacen.pasosPorDia()) }
    var clima by remember { mutableStateOf<EstadoClima>(EstadoClima.Cargando) }
    var abierta by remember { mutableStateOf<Hallazgo?>(null) }
    var sinPermiso by remember { mutableStateOf(!contexto.puedeContar()) }
    var privacidad by remember { mutableStateOf(false) }
    var resumen by remember { mutableStateOf<Pair<Recorrido, List<Hallazgo>>?>(null) }
    val recorridos = remember(EnPaseo.activo) { almacen.recorridos() }
    val album = remember(EnPaseo.deEstePaseo) { almacen.album() }

    val dueno = LocalLifecycleOwner.current
    // La luz sigue al sol de verdad en la zona de la persona. Se redondea para no repintar sin necesidad.
    var reloj by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { reloj = System.currentTimeMillis() / 300_000 * 300_000; delay(60_000) } } }
    val listo = clima as? EstadoClima.Listo
    val luz = remember(reloj, listo?.actual?.codigo, listo?.nubes) { Luz.ahora(almacen.zonaClima, reloj, listo?.actual?.codigo, listo?.nubes) }

    // Con la app a la vista: pasos cada pocos segundos.
    LaunchedEffect(EnPaseo.activo, sinPermiso) {
        dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            sinPermiso = !contexto.puedeContar()
            // Durante el paseo los anota el servicio.
            if (!EnPaseo.activo) launch { escucharContador(contexto) { almacen.registrar(it); pasos = almacen.pasosPorDia() } }
            while (true) { pasos = almacen.pasosPorDia(); delay(4_000) }
        }
    }
    LaunchedEffect(Unit) {
        dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Primero lo guardado, al instante. A internet se va solo si ya venció, y el consejo se recalcula cada minuto.
            withContext(Dispatchers.IO) { contexto.ultimaZona() }?.let { almacen.zonaClima = it }
            var p = almacen.pronostico
            var fallas = 0; var intento = 0L
            while (true) {
                val ms = System.currentTimeMillis()
                p?.let { clima = it.estado(LocalDateTime.now(), ms) }
                if (ClimaRemoto.conviene(p, ms, fallas, intento)) {
                    val zona = almacen.zonaClima; intento = ms
                    val nuevo = withContext(Dispatchers.IO) { runCatching { almacen.guardarPronostico(String(bajar(ClimaRemoto.direccion(zona))), zona, ms) }.getOrNull() }
                    if (nuevo != null) { p = nuevo; fallas = 0 } else fallas++
                    clima = p?.estado(LocalDateTime.now(), ms) ?: EstadoClima.SinDatos
                }
                delay(60_000)
            }
        }
    }

    // El paseo se cerró solo: al volver a la app se ve el resumen.
    LaunchedEffect(EnPaseo.cerradoSolo) {
        EnPaseo.cerradoSolo?.let { resumen = it to EnPaseo.deEstePaseo; enCamino = false; EnPaseo.cerradoSolo = null }
    }
    // Registro: una vez por día de uso, y enseguida cuando la persona lo cambia.
    LaunchedEffect(registro) {
        if (Registro.activo && !registro) dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            withContext(Dispatchers.IO) { runCatching { Registro.sincronizar(almacen) } }
        }
    }

    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        sinPermiso = !contexto.puedeContar()
        if (!sinPermiso) { PaseoService.empezar(contexto); enCamino = true }
        else if (Build.VERSION.SDK_INT >= 29 && !(contexto as ComponentActivity).shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)) {
            // Android ya no vuelve a preguntar: se abre directamente el ajuste.
            contexto.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null)))
        }
    }
    val salir = {
        if (EnPaseo.activo) enCamino = true
        else pedir.launch(buildList {
            if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())
    }
    val avisoPasos = when {
        sinPermiso -> "Falta un permiso para contar sus pasos."
        contexto.sensorDePasos() == null -> "Este teléfono no trae contador de pasos. Se cuentan solo durante el paseo, de forma aproximada."
        else -> null
    }
    val darPermiso = if (sinPermiso) ({ contexto.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null))) }) else null
    val verFuente = { url: String -> runCatching { contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }; Unit }

    val escucharTodo = { hs: List<Hallazgo> -> if (Voz.hablando) Voz.callar() else Voz.decir(contexto, hs.map { "${it.titulo}. ${it.texto}" }) }

    val historia = EnPaseo.historia ?: abierta
    val cerrarHistoria = { Voz.callar(); EnPaseo.historia = null; abierta = null }
    BackHandler(privacidad || registro && !bienvenida && almacen.registroVisto || historia != null || resumen != null || enCamino || solapa != Solapa.HOY) {
        if (privacidad) privacidad = false else if (registro) registro = false else if (historia != null) cerrarHistoria() else if (resumen != null) { Voz.callar(); resumen = null } else if (enCamino) enCamino = false else solapa = Solapa.HOY
    }

    Tema(luz) { when {
        privacidad -> PantallaPrivacidad(remember { cargarPrivacidad(contexto) }) { privacidad = false }
        bienvenida -> PantallaBienvenida({ privacidad = true }) { almacen.bienvenidaVista = true; bienvenida = false }
        registro -> PantallaRegistro(
            almacen.persona,
            alGuardar = { n, e, z -> almacen.registrarPersona(n, e, z); registro = false },
            alSeguir = { almacen.registroVisto = true; registro = false },
            alBorrar = if (almacen.persona == null) null else ({ almacen.borrarPersona(); registro = false }), alPrivacidad = { privacidad = true },
        )
        historia != null -> PantallaHistoria(
            historia, Voz.hablando, Voz.disponible,
            alEscuchar = { if (Voz.hablando) Voz.callar() else Voz.decir(contexto, historia.texto) },
            alVerFuente = { verFuente(historia.enlace) }, alCerrar = cerrarHistoria,
        )
        resumen != null -> resumen!!.let { (r, hs) ->
            PantallaResumen(r, hs, Voz.hablando, Voz.disponible, { escucharTodo(hs.reversed()) }) { Voz.callar(); resumen = null }
        }
        enCamino -> PantallaCamino(
            EnPaseo.estado, EnPaseo.lugar, EnPaseo.recorrido(), EnPaseo.aca, EnPaseo.invitacion, EnPaseo.deEstePaseo,
            alPreguntar = { PaseoService.preguntar(contexto) },
            alUbicacion = {
                if (contexto.tiene(Manifest.permission.ACCESS_FINE_LOCATION)) contexto.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                else { PaseoService.terminar(contexto); enCamino = false; contexto.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null))) }
            },
            alMapa = { enCamino = false; solapa = Solapa.MAPA },
            alAbrir = { abierta = it },
            alTerminar = { Voz.callar(); resumen = EnPaseo.recorrido() to EnPaseo.deEstePaseo; PaseoService.terminar(contexto); enCamino = false },
            breve = EnPaseo.breve, alFuente = verFuente, sonido = Fondo.elegido, alSonido = { Fondo.elegir(contexto, it) },
            medida = EnPaseo.medida, alMedida = { PaseoService.medir(contexto, it) },
        )
        else -> Marco(solapa, { solapa = it }) { barra ->
            when (solapa) {
                Solapa.HOY -> PantallaHoy(clima, pasos, LocalDate.now(), album.size, avisoPasos, EnPaseo.activo, salir)
                Solapa.ALBUM -> PantallaAlbum(album, Voz.hablando, Voz.disponible, { escucharTodo(album) }, { Voz.probarOtra(contexto) }) { abierta = it }
                Solapa.MAPA -> PantallaMapa(EnPaseo.aca, recorridos, if (EnPaseo.activo) EnPaseo.camino else emptyList(), album, barra) { abierta = it }
                Solapa.PASOS -> PantallaPasos(pasos, LocalDate.now(), if (Registro.activo) ({ registro = true }) else null, { privacidad = true }, avisoPasos, darPermiso, verFuente)
            }
        }
    } }
}
