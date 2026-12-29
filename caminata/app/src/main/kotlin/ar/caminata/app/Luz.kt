package ar.caminata.app

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import ar.caminata.nucleo.Punto
import ar.caminata.nucleo.Sol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Cuadrícula de 8 puntos: toda separación, relleno y medida sale de acá. */
object Esp {
    val medio = 8.dp; val uno = 16.dp; val dos = 24.dp; val tres = 32.dp
    val toque = 64.dp; val boton = 80.dp
}

private val atkinson = FontFamily(Font(R.font.atkinson_regular), Font(R.font.atkinson_bold, FontWeight.Bold))

/** Escala tipográfica: cinco tamaños, cada uno cerca de un tercio mayor que el anterior, con renglones múltiplos de 8. */
object Letra {
    private fun e(tam: Int, renglon: Int, peso: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = atkinson, fontSize = tam.sp, lineHeight = renglon.sp, fontWeight = peso)
    val nota = e(18, 24)
    val cuerpo = e(24, 32)
    val titulo = e(32, 40, FontWeight.Bold)
    val titular = e(40, 48, FontWeight.Bold)
    val cifra = e(56, 64, FontWeight.Bold)
}

private fun mezcla(a: Color, b: Color, t: Float) = lerp(a, b, t.coerceIn(0f, 1f))

/** La luz del momento: tiñe el paisaje y decide si el vidrio es claro u oscuro. */
data class Luz(
    val altura: Float, val avance: Float, val luna: Float, val nubes: Float, val lluvia: Boolean,
    /** De arriba hacia el horizonte. */
    val cielo: List<Color>, val ambiente: Color, val brillo: Color,
) {
    val noche get() = altura < -3f

    // Colores de lectura. LuzTest mide que se lean sobre el vidrio aunque atrás haya blanco o negro puros.
    val tinta get() = if (noche) Color(0xFFF6F8F7) else Color(0xFF16211A)
    val suave get() = if (noche) Color(0xFFDCE5E6) else Color(0xFF334036)
    val acento get() = if (noche) Color(0xFFFFD980) else Color(0xFF23421F)
    val alerta get() = if (noche) Color(0xFFFFCDBB) else Color(0xFF6E200F)
    val boton get() = if (noche) Color(0xFFF2B632) else Color(0xFF2F4A2B)
    val botonTinta get() = if (noche) Color(0xFF16211A) else Color.White
    val vidrio get() = if (noche) Color(0xFF0E1826).copy(alpha = .72f) else Color.White.copy(alpha = .72f)
    /** Mientras no está listo el desenfoque, el vidrio va más cargado. */
    val vidrioCargado get() = vidrio.copy(alpha = .92f)
    val capa get() = if (noche) Color(0xFF0E1826).copy(alpha = .40f) else Color.White.copy(alpha = .48f)
    val borde get() = Color.White.copy(alpha = if (noche) .24f else .80f)
    val campo get() = if (noche) Color(0xFF16222F) else Color.White
    val surco get() = if (noche) Color.White.copy(alpha = .20f) else Color(0xFF16211A).copy(alpha = .14f)

    companion object {
        private class Paso(val altura: Float, val cielo: List<Long>, val ambiente: Long, val brillo: Long)
        private val pasos = listOf(
            Paso(-14f, listOf(0xFF0A1230, 0xFF14214A, 0xFF263865, 0xFF3D4F7C), 0xFF5E6C9C, 0xFFDCE6FF),
            Paso(-5f, listOf(0xFF1B2858, 0xFF4B4580, 0xFFA5648A, 0xFFE8967C), 0xFF84789E, 0xFFFFB38A),
            Paso(1f, listOf(0xFF456399, 0xFFA084A6, 0xFFF2A67E, 0xFFFFCD80), 0xFFECBCA2, 0xFFFFC27A),
            Paso(10f, listOf(0xFF5B9ACB, 0xFF9CC6DC, 0xFFF1DDB8, 0xFFFFE5B2), 0xFFFFEACB, 0xFFFFE2A0),
            Paso(30f, listOf(0xFF3E90CE, 0xFF7DBCE2, 0xFFBCE0EE, 0xFFE4F3F0), 0xFFFFFFF8, 0xFFFFF6D8),
        )

        fun de(sol: Sol, luna: Double, nubes: Float, lluvia: Boolean): Luz {
            val h = sol.altura.toFloat()
            val i = pasos.indexOfLast { it.altura <= h }.coerceIn(0, pasos.size - 2)
            val (a, b) = pasos[i] to pasos[i + 1]
            val t = (h - a.altura) / (b.altura - a.altura)
            val rosa = if (sol.deManana) (1 - abs(h) / 12f).coerceIn(0f, 1f) * .4f else 0f // El amanecer es más rosado que la tarde.
            val gris = nubes * if (lluvia) .85f else .5f
            fun velo(c: Color): Color {
                val g = c.luminance().let { Math.sqrt(it.toDouble()).toFloat() } * if (lluvia) .82f else .95f
                return mezcla(c, Color(g * .94f, g * .98f, (g * 1.03f).coerceAtMost(1f)), gris)
            }
            val cielo = a.cielo.indices.map { k -> velo(mezcla(mezcla(Color(a.cielo[k]), Color(b.cielo[k]), t), Color(0xFFF7B7C4), rosa * k / 3f)) }
            val ambiente = mezcla(mezcla(Color(a.ambiente), Color(b.ambiente), t), Color(0xFF8E9AA0), if (h > 0) gris * .5f else 0f)
            return Luz(h, sol.avance.toFloat(), luna.toFloat(), nubes, lluvia, cielo, ambiente, mezcla(Color(a.brillo), Color(b.brillo), t))
        }

        /** @param codigo código de tiempo de Open-Meteo, o null si no hay datos: ahí se pintan unas pocas nubes. */
        fun ahora(p: Punto, milisegundos: Long, codigo: Int?, cubierto: Int? = null) = de(
            Sol.en(p, milisegundos), Sol.luna(milisegundos),
            when { cubierto != null && (codigo ?: 0) < 51 -> cubierto / 100f; codigo == null -> .3f; codigo == 0 -> .1f; codigo == 1 -> .25f; codigo == 2 -> .5f; else -> 1f }, codigo != null && codigo >= 51,
        )

        val dia = de(Sol(38.0, .32), .3, .25f, false)
    }
}

val LocalLuz = staticCompositionLocalOf { Luz.dia }

/** Fondo desenfocado del tamaño de la pantalla: cada vidrio muestra el pedazo que tiene detrás. */
class Borroso(val imagen: ImageBitmap, val tamano: IntSize)
val LocalBorroso = staticCompositionLocalOf<MutableState<Borroso?>> { mutableStateOf(null) }

/** Desenfoque hecho a mano sobre una imagen mínima: anda en todos los teléfonos, no solo en los nuevos. */
private fun desenfocar(b: Bitmap, radio: Int): ImageBitmap {
    val w = b.width; val h = b.height
    var de = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
    fun pasada(largo: Int, otro: Int, indice: (Int, Int) -> Int) {
        val a = IntArray(w * h)
        for (o in 0 until otro) for (i in 0 until largo) {
            var r = 0; var g = 0; var z = 0
            for (k in -radio..radio) { val c = de[indice((i + k).coerceIn(0, largo - 1), o)]; r += c shr 16 and 255; g += c shr 8 and 255; z += c and 255 }
            val n = 2 * radio + 1
            a[indice(i, o)] = (255 shl 24) or (r / n shl 16) or (g / n shl 8) or z / n
        }
        de = a
    }
    repeat(2) { pasada(w, h) { x, y -> y * w + x }; pasada(h, w) { y, x -> y * w + x } }
    return Bitmap.createBitmap(de, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private const val MINIMO = 72

fun borrosoDe(t: IntSize, radio: Int, dibujar: DrawScope.() -> Unit): Borroso {
    val h = (MINIMO * t.height / t.width.coerceAtLeast(1)).coerceIn(16, 400)
    val b = ImageBitmap(MINIMO, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(MINIMO.toFloat(), h.toFloat()), dibujar)
    return Borroso(desenfocar(b.asAndroidBitmap(), radio), t)
}

/** La foto se recorta para llenar la pantalla sin deformarse. */
private fun DrawScope.llenar(foto: ImageBitmap) {
    val (w, h) = size.width.toInt() to size.height.toInt()
    val ancho = minOf(foto.width, foto.height * w / h).coerceAtLeast(1); val alto = minOf(foto.height, foto.width * h / w).coerceAtLeast(1)
    drawImage(foto, IntOffset((foto.width - ancho) / 2, (foto.height - alto) / 2), IntSize(ancho, alto), dstSize = IntSize(w, h), filterQuality = FilterQuality.Medium)
}

/** Imagen a pantalla completa: el paisaje nítido, o solo su luz (`nitido = false`), o la luz de una foto. */
@Composable
fun Fondo(nitido: Boolean = true, foto: ImageBitmap? = null, contenido: @Composable BoxScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val luz = LocalLuz.current
    val t = IntSize(constraints.maxWidth, constraints.maxHeight)
    val borroso = remember(luz, foto, t) { if (foto == null) borrosoDe(t, 3) { paisaje(luz) } else borrosoDe(t, 5) { llenar(foto) } }
    IconosDelSistema(!luz.noche)
    // Los materiales tardan un instante: hasta que están, se ve el paisaje liso (o el de la luz anterior).
    val conPaisaje = nitido && foto == null
    var materia by remember { mutableStateOf(Materia.guardada(luz, t.width, t.height)) }
    LaunchedEffect(luz, t, conPaisaje) { if (conPaisaje) materia = withContext(Dispatchers.Default) { Materia.de(luz, t.width, t.height) } }
    // La capa aparte hace que el teléfono lo pinte una sola vez y no en cada cuadro.
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        if (conPaisaje) paisaje(luz, materia) else drawImage(borroso.imagen, dstSize = t, filterQuality = FilterQuality.High)
    }
    CompositionLocalProvider(LocalBorroso provides remember(borroso) { mutableStateOf(borroso) }) { Box(Modifier.fillMaxSize(), content = contenido) }
}

/** Para pantallas con mapa a pantalla completa: MapaPropio deja acá su propio desenfoque. */
@Composable
fun FondoMapa(contenido: @Composable () -> Unit) {
    IconosDelSistema(true)
    CompositionLocalProvider(LocalBorroso provides remember { mutableStateOf(null) }, content = contenido)
}

/** Hora y batería del teléfono: oscuras sobre fondo claro, claras de noche. */
@Composable
fun IconosDelSistema(oscuros: Boolean) {
    val vista = LocalView.current
    SideEffect {
        (vista.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, vista).apply { isAppearanceLightStatusBars = oscuros; isAppearanceLightNavigationBars = oscuros }
        }
    }
}

val FormaPanel = RoundedCornerShape(32.dp)
val FormaCapa = RoundedCornerShape(24.dp)
val FormaChica = RoundedCornerShape(16.dp)

/** Panel de vidrio que flota: sombra, fondo desenfocado, tinte y un filo de luz arriba. */
@Composable
fun Vidrio(modifier: Modifier = Modifier, forma: Shape = FormaPanel, contenido: @Composable ColumnScope.() -> Unit) {
    val luz = LocalLuz.current; val fondo = LocalBorroso.current
    var lugar by remember { mutableStateOf(Offset.Zero) }
    Column(
        modifier.shadow(16.dp, forma, clip = false, ambientColor = Color(0xFF0E1826), spotColor = Color(0xFF0E1826)).clip(forma)
            .onGloballyPositioned { lugar = it.positionInRoot() }
            .drawBehind {
                val borroso = fondo.value
                borroso?.let { drawImage(it.imagen, dstOffset = IntOffset(-lugar.x.toInt(), -lugar.y.toInt()), dstSize = it.tamano, filterQuality = FilterQuality.High) }
                drawRect(if (borroso == null) luz.vidrioCargado else luz.vidrio)
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (luz.noche) .06f else .30f), Color.Transparent), endY = 96.dp.toPx()))
            }
            .border(1.dp, Brush.verticalGradient(listOf(luz.borde, luz.borde.copy(alpha = luz.borde.alpha * .25f))), forma),
        content = contenido,
    )
}

/** Segunda capa, apoyada sobre el vidrio. */
@Composable
fun Modifier.capa(forma: Shape = FormaCapa) = LocalLuz.current.let { clip(forma).background(it.capa).border(1.dp, it.borde.copy(alpha = it.borde.alpha * .5f), forma) }

/** Lo que se desliza se desvanece abajo, en vez de cortarse contra los botones. */
fun Modifier.desvanece(desde: Dp = Esp.dos) = drawWithContent {
    drawIntoCanvas { c ->
        c.saveLayer(Rect(Offset.Zero, size), Paint())
        drawContent()
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - desde.toPx(), endY = size.height), blendMode = BlendMode.DstIn)
        c.restore()
    }
}
