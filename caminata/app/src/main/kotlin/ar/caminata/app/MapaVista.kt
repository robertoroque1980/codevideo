package ar.caminata.app

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ar.caminata.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/** Teselas de OpenStreetMap, guardadas dos semanas: menos datos móviles y mapa sin conexión donde ya se caminó. */
object Teselas {
    private const val DOS_SEMANAS = 14L * 24 * 60 * 60 * 1000
    private val turnos = Semaphore(2)
    fun archivo(c: Context, z: Int, x: Int, y: Int) = File(File(c.cacheDir, "mapa").apply { mkdirs() }, "$z-$x-$y.png")

    suspend fun traer(c: Context, z: Int, x: Int, y: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val f = archivo(c, z, x, y)
        fun leer() = if (f.exists()) BitmapFactory.decodeFile(f.path)?.asImageBitmap() else null
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > DOS_SEMANAS) turnos.withPermit {
            // Si no hay conexión se usa la copia vieja.
            runCatching { bajar("https://tile.openstreetmap.org/$z/$x/$y.png") }.getOrNull()?.let(f::writeBytes)
        }
        leer()
    }
}

/**
 * Mapa propio. Se dibuja a escala de la pantalla, así los nombres de las calles se ven grandes.
 * `movible` permite arrastrar; si no, sigue siempre a la persona.
 */
@Composable
fun MapaPropio(
    aca: Punto?, recorridos: List<List<Punto>>, actual: List<Punto>, hallazgos: List<Hallazgo>, movible: Boolean,
    modifier: Modifier, alAbrir: (Hallazgo) -> Unit = {}, alTocar: () -> Unit = {},
    /** A qué altura de la pantalla queda la persona, y cuánto tapa la barra de abajo. */
    foco: Float = .5f, abajo: Dp = 0.dp,
) {
    val contexto = LocalContext.current
    val inicio = aca ?: hallazgos.firstNotNullOfOrNull { it.punto } ?: recorridos.lastOrNull()?.lastOrNull() ?: Punto(-34.508, -58.48)
    var z by remember { mutableIntStateOf(16) }
    var sigue by remember { mutableStateOf(true) }
    var centroPunto by remember { mutableStateOf(inicio) }
    LaunchedEffect(aca, sigue) { if (sigue && aca != null) centroPunto = aca }

    BoxWithConstraints(modifier.clipToBounds().background(Color(0xFFDDE3DC)).semantics { contentDescription = "Mapa del barrio" }) {
        val escala = LocalDensity.current.density
        val ancho = constraints.maxWidth.toFloat()
        val alto = constraints.maxHeight.toFloat()
        val centro = Mapa.aMundo(centroPunto, z).let { Mundo(it.x, it.y + (.5 - foco) * alto / escala) }
        val visibles = Mapa.visibles(centro, (ancho / escala).toDouble(), (alto / escala).toDouble(), z)
        val imagenes = remember { mutableStateMapOf<Triple<Int, Int, Int>, ImageBitmap>() }
        LaunchedEffect(z, visibles) {
            val claves = visibles.map { (x, y) -> Triple(z, x, y) }.toSet()
            if (imagenes.size > 60) imagenes.keys.filter { it !in claves }.forEach(imagenes::remove)
            claves.filter { it !in imagenes }.forEach { k -> launch { Teselas.traer(contexto, k.first, k.second, k.third)?.let { imagenes[k] = it } } }
        }
        fun pantalla(p: Punto) = Mapa.aMundo(p, z).let { Offset(((it.x - centro.x) * escala + ancho / 2).toFloat(), ((it.y - centro.y) * escala + alto / 2).toFloat()) }
        val centroAhora by rememberUpdatedState(centroPunto)
        val pines by rememberUpdatedState(hallazgos.mapNotNull { h -> h.punto?.let { h to pantalla(it) } })
        val tocar by rememberUpdatedState(alTocar)
        val abrir by rememberUpdatedState(alAbrir)

        val dibujar: DrawScope.(Map<Triple<Int, Int, Int>, ImageBitmap>) -> Unit = { listas ->
            val lado = ceil(Mapa.LADO * escala).toInt()
            visibles.forEach { (x, y) ->
                listas[Triple(z, x, y)]?.let { img ->
                    drawImage(
                        img, dstOffset = IntOffset(floor((x * Mapa.LADO - centro.x) * escala + ancho / 2).toInt(), floor((y * Mapa.LADO - centro.y) * escala + alto / 2).toInt()),
                        dstSize = IntSize(lado, lado), filterQuality = FilterQuality.High,
                    )
                }
            }
            fun camino(ps: List<Punto>, color: Color, g: Float) = drawPath(Path().apply {
                ps.forEachIndexed { i, p ->
                    val o = pantalla(p)
                    if (i == 0 || Explorar.metros(ps[i - 1], p) > Recorrido.SALTO) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                }
            }, color, style = Stroke(g.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            recorridos.forEach { camino(it, Pal.hoja.copy(alpha = .55f), 6f) }
            if (actual.size > 1) { camino(actual, Pal.blanco, 12f); camino(actual, Pal.teja, 8f) }
            pines.forEach { (_, o) ->
                drawCircle(Pal.tinta, 13.dp.toPx(), o); drawCircle(Pal.sol, 10.dp.toPx(), o); drawCircle(Pal.tinta, 3.5.dp.toPx(), o)
            }
            aca?.let { val o = pantalla(it); drawCircle(Pal.blanco, 15.dp.toPx(), o); drawCircle(Color(0xFF1F6FB2), 11.dp.toPx(), o) }
        }
        // El mismo mapa, mínimo y desenfocado, para los vidrios que flotan encima.
        val vidrio = LocalBorroso.current
        LaunchedEffect(centro, visibles, imagenes.size, actual.size, hallazgos.size) {
            val listas = imagenes.toMap()
            vidrio.value = withContext(Dispatchers.Default) {
                borrosoDe(IntSize(ancho.toInt(), alto.toInt()), 2) { drawRect(Color(0xFFDDE3DC)); val e = size.width / ancho; withTransform({ scale(e, e, Offset.Zero) }) { dibujar(listas) } }
            }
        }

        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(movible) {
                    detectTapGestures { t ->
                        val h = if (movible) pines.minByOrNull { hypot(it.second.x - t.x, it.second.y - t.y) }?.takeIf { hypot(it.second.x - t.x, it.second.y - t.y) < 36.dp.toPx() } else null
                        if (h != null) abrir(h.first) else tocar()
                    }
                }
                .pointerInput(movible, z) {
                    if (movible) detectDragGestures { cambio, d ->
                        cambio.consume(); sigue = false
                        val m = Mapa.aMundo(centroAhora, z)
                        centroPunto = Mapa.aPunto(Mundo(m.x - d.x / escala, m.y - d.y / escala), z)
                    }
                },
        ) {
            dibujar(imagenes)
        }
        Text("© OpenStreetMap", (if (movible) Modifier.align(Alignment.BottomStart).padding(start = Esp.uno, bottom = abajo) else Modifier.align(Alignment.TopStart).statusBarsPadding().padding(Esp.medio)).clip(FormaChica).background(Color(0xCCFFFFFF)).padding(horizontal = Esp.medio), fontSize = 14.sp, color = Pal.tinta)
        if (movible) Column(Modifier.align(Alignment.BottomEnd).padding(end = Esp.uno, bottom = abajo + Esp.medio), verticalArrangement = Arrangement.spacedBy(Esp.medio), horizontalAlignment = Alignment.End) {
            if (!sigue && aca != null) BotonMapa("Dónde estoy", "Dónde estoy") { sigue = true }
            BotonMapa("+", "Acercar") { z = (z + 1).coerceAtMost(18) }
            BotonMapa("−", "Alejar") { z = (z - 1).coerceAtLeast(12) }
        }
    }
}

@Composable
private fun BotonMapa(texto: String, descripcion: String, alTocar: () -> Unit) = Vidrio(
    Modifier.clip(FormaCapa).clickable(role = Role.Button, onClick = alTocar).semantics { contentDescription = descripcion }, FormaCapa,
) {
    Box(Modifier.heightIn(min = Esp.toque).widthIn(min = Esp.toque).padding(horizontal = Esp.uno), contentAlignment = Alignment.Center) {
        Text(texto, color = LocalLuz.current.acento, style = if (texto.length == 1) Letra.titulo else Letra.cuerpo, fontWeight = FontWeight.Bold)
    }
}
