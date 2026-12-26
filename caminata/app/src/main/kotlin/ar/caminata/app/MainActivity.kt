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
import ar.caminata.nucleo.Clima
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        ContadorWorker.programar(this)
        setContent { Tema { App() } }
    }
}

@Composable
private fun App() {
    val contexto = LocalContext.current
    val almacen = remember { Almacen(contexto) }
    val paseo = remember { cargarPaseo(contexto) }
    var bienvenida by remember { mutableStateOf(!almacen.bienvenidaVista) }
    var solapa by rememberSaveableSolapa()
    var enCamino by remember { mutableStateOf(EnPaseo.activo) }
    var pasos by remember { mutableStateOf(almacen.pasosPorDia()) }
    var clima by remember { mutableStateOf<EstadoClima>(EstadoClima.Cargando) }
    var abierta by remember { mutableStateOf<String?>(null) }
    var sinPermiso by remember { mutableStateOf(!contexto.puedeContar()) }
    val visitadas = remember(EnPaseo.cambios) { almacen.visitadas }

    // Con la app a la vista: pasos cada pocos segundos, clima cada media hora.
    val dueno = LocalLifecycleOwner.current
    LaunchedEffect(EnPaseo.activo, sinPermiso) {
        dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            sinPermiso = !contexto.puedeContar()
            while (true) {
                if (!EnPaseo.activo) leerContador(contexto)?.let { almacen.registrar(it) }
                pasos = almacen.pasosPorDia()
                delay(4_000)
            }
        }
    }
    LaunchedEffect(Unit) {
        dueno.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val horas = withContext(Dispatchers.IO) { runCatching { ClimaRemoto.traer(paseo.climaLat, paseo.climaLon) }.getOrNull() }
                val ahora = LocalTime.now().hour
                val consejo = horas?.let { Clima.aconsejar(it, ahora) }
                clima = if (horas == null || consejo == null) EstadoClima.SinDatos
                else EstadoClima.Listo(consejo, horas.first { it.hora == ahora }, Clima.lluviaProxima(horas, ahora) ?: 0, ahora)
                delay(30 * 60_000L)
            }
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
    val verFuente = { url: String -> runCatching { contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }; Unit }

    val historia = EnPaseo.historia ?: paseo.paradas.firstOrNull { it.id == abierta }
    val cerrarHistoria = { Voz.callar(); EnPaseo.historia = null; abierta = null }
    BackHandler(historia != null || enCamino || solapa != Solapa.HOY) {
        if (historia != null) cerrarHistoria() else if (enCamino) enCamino = false else solapa = Solapa.HOY
    }

    when {
        bienvenida -> PantallaBienvenida { almacen.bienvenidaVista = true; bienvenida = false }
        historia != null -> PantallaHistoria(
            historia, Voz.hablando, Voz.disponible,
            alEscuchar = { if (Voz.hablando) Voz.callar() else Voz.decir(contexto, historia.historia) },
            alVerFuente = { verFuente(historia.enlace) }, alCerrar = cerrarHistoria,
        )
        enCamino -> PantallaPaseo(
            paseo, visitadas, EnPaseo.pasos,
            // Sin sensor de pasos no se puede exigir caminata: se confía en la persona.
            if (contexto.sensorDePasos() == null) 0 else EnPaseo.faltanPasos(),
            alLlegar = { paseo.paradas.firstOrNull { it.id !in visitadas }?.let { EnPaseo.desbloquear(contexto, it) } },
            alTerminar = { Voz.callar(); PaseoService.terminar(contexto); enCamino = false },
        )
        else -> Marco(solapa, { solapa = it }) {
            when (solapa) {
                Solapa.HOY -> PantallaHoy(clima, pasos, LocalDate.now(), paseo, visitadas.size, contexto.sensorDePasos() != null, EnPaseo.activo, salir)
                Solapa.ALBUM -> PantallaAlbum(paseo, visitadas) { abierta = it.id }
                Solapa.PASOS -> PantallaPasos(pasos, LocalDate.now(), verFuente)
            }
        }
    }
}
