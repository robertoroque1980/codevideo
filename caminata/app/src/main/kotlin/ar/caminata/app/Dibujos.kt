package ar.caminata.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect

object Pal {
    val tinta = Color(0xFF1D2B1F); val oliva = Color(0xFF2F4A2B); val hoja = Color(0xFF6E8F4E)
    val rio = Color(0xFFB88A5B); val rioClaro = Color(0xFFCFA97E)
    val cielo = Color(0xFFBFDDE8); val niebla = Color(0xFFEAF3F4); val gris = Color(0xFFA9B9C0)
    val sol = Color(0xFFF2B632); val teja = Color(0xFFB5482E); val blanco = Color.White
    val apagado = Color(0xFFD5DEDF); val textoSuave = Color(0xFF465548)
}

enum class Cielo { SOL, NUBE, LLUVIA, NOCHE }

private fun DrawScope.r(c: Color, x: Float, y: Float, w: Float, h: Float, radio: Float = 0f) =
    drawRoundRect(c, Offset(x * size.width, y * size.height), Size(w * size.width, h * size.height), CornerRadius(radio * size.width))
private fun DrawScope.o(c: Color, x: Float, y: Float, radio: Float) =
    drawCircle(c, radio * size.width, Offset(x * size.width, y * size.height))
private fun DrawScope.l(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, g: Float) =
    drawLine(c, Offset(x1 * size.width, y1 * size.height), Offset(x2 * size.width, y2 * size.height), g * size.width, StrokeCap.Round)
private fun DrawScope.pol(c: Color, vararg p: Float) = drawPath(Path().apply {
    moveTo(p[0] * size.width, p[1] * size.height)
    for (i in 2 until p.size step 2) lineTo(p[i] * size.width, p[i + 1] * size.height)
    close()
}, c)

/** Portada: el río color de león, la arboleda y el camino, con el cielo del momento. */
@Composable
fun Escena(cielo: Cielo, modifier: Modifier) = Canvas(modifier) {
    clipRect {
        val noche = cielo == Cielo.NOCHE
        drawRect(when (cielo) { Cielo.SOL -> Pal.cielo; Cielo.NUBE -> Color(0xFFCAD8DC); Cielo.LLUVIA -> Pal.gris; Cielo.NOCHE -> Color(0xFF26384A) })
        when (cielo) {
            Cielo.SOL -> { o(Pal.sol.copy(alpha = .3f), .78f, .24f, .13f); o(Pal.sol, .78f, .24f, .09f) }
            Cielo.NOCHE -> { o(Color(0xFFF4EBCB), .78f, .24f, .07f); o(Color(0xFF26384A), .81f, .21f, .06f) }
            else -> {
                val n = if (cielo == Cielo.LLUVIA) Color(0xFF6F828B) else Pal.blanco
                o(n, .66f, .26f, .07f); o(n, .75f, .20f, .09f); o(n, .85f, .26f, .07f); r(n, .60f, .26f, .32f, .14f, .06f)
                if (cielo == Cielo.LLUVIA) for (k in 0..4) l(Pal.blanco, .64f + k * .06f, .46f, .62f + k * .06f, .56f, .008f)
            }
        }
        // Río y velero
        r(if (noche) Color(0xFF5E5148) else Pal.rio, 0f, .58f, 1f, .42f)
        for (k in 0..3) l(Pal.rioClaro, .12f + k * .22f, .63f + (k % 2) * .04f, .22f + k * .22f, .63f + (k % 2) * .04f, .006f)
        pol(Pal.blanco, .40f, .34f, .40f, .57f, .50f, .57f); pol(Pal.teja, .385f, .40f, .385f, .57f, .33f, .57f)
        pol(Pal.oliva, .32f, .585f, .51f, .585f, .48f, .63f, .35f, .63f)
        // Costa y camino
        drawPath(Path().apply {
            moveTo(0f, size.height * .74f)
            cubicTo(size.width * .3f, size.height * .66f, size.width * .6f, size.height * .86f, size.width, size.height * .72f)
            lineTo(size.width, size.height); lineTo(0f, size.height); close()
        }, Pal.hoja)
        drawPath(Path().apply {
            moveTo(size.width * .1f, size.height * 1.02f)
            cubicTo(size.width * .35f, size.height * .82f, size.width * .6f, size.height * .98f, size.width * 1.02f, size.height * .82f)
        }, Color(0xFFF3E6CB), style = Stroke(size.width * .05f, cap = StrokeCap.Round))
        // Árboles
        for ((x, e) in listOf(.09f to 1f, .22f to .75f)) {
            l(Color(0xFF6B4A2F), x, .80f, x, .55f, .02f * e)
            o(Pal.oliva, x, .46f, .085f * e); o(Pal.hoja, x + .03f, .42f, .05f * e)
        }
    }
}

/** Ilustración de respaldo cuando no hay foto libre. */
@Composable
fun Lamina(nombre: String, modifier: Modifier, apagado: Boolean = false) = Canvas(modifier) {
    fun c(color: Color) = if (apagado) Color(0xFF93A3A5) else color
    clipRect {
        drawRect(if (apagado) Pal.apagado else Pal.cielo)
        r(if (apagado) Color(0xFFC2CDCE) else Pal.hoja, 0f, .80f, 1f, .20f)
        when (nombre) {
            "tranvia" -> {
                r(if (apagado) Color(0xFFB3C0C1) else Color(0xFF6D7470), 0f, .80f, 1f, .20f)
                l(c(Pal.tinta), 0f, .16f, 1f, .16f, .006f); l(c(Pal.tinta), .5f, .28f, .58f, .16f, .01f)
                r(c(Pal.teja), .20f, .28f, .60f, .46f, .03f); r(c(Color(0xFFF3E6CB)), .20f, .36f, .60f, .20f)
                for (k in 0..3) r(c(Color(0xFF4F7384)), .235f + k * .14f, .38f, .11f, .16f, .01f)
                o(c(Pal.tinta), .33f, .77f, .045f); o(c(Pal.tinta), .67f, .77f, .045f); o(c(Pal.sol), .5f, .66f, .02f)
            }
            "escuela" -> {
                r(c(Color(0xFFF3E6CB)), .15f, .42f, .70f, .40f); r(c(Pal.teja), .13f, .37f, .74f, .06f)
                for (k in listOf(.20f, .32f, .62f, .74f)) r(c(Color(0xFF4F7384)), k, .50f, .07f, .13f, .008f)
                r(c(Pal.oliva), .45f, .58f, .10f, .24f, .01f)
                l(c(Pal.tinta), .5f, .37f, .5f, .10f, .008f)
                r(c(Color(0xFF74ACDF)), .505f, .11f, .15f, .05f); r(c(Pal.blanco), .505f, .16f, .15f, .05f); r(c(Color(0xFF74ACDF)), .505f, .21f, .15f, .05f)
                if (!apagado) o(Pal.sol, .58f, .185f, .012f)
            }
            "castillo" -> {
                r(c(Color(0xFFE2D3B8)), .28f, .42f, .44f, .40f)
                for (x in listOf(.20f, .64f)) {
                    r(c(Color(0xFFF3E6CB)), x, .32f, .16f, .50f); pol(c(Pal.oliva), x - .02f, .32f, x + .08f, .06f, x + .18f, .32f)
                    r(c(Color(0xFF4F7384)), x + .055f, .42f, .05f, .12f, .025f)
                }
                pol(c(Pal.oliva), .36f, .42f, .5f, .24f, .64f, .42f)
                r(c(Color(0xFF4F7384)), .41f, .48f, .06f, .11f, .008f); r(c(Color(0xFF4F7384)), .53f, .48f, .06f, .11f, .008f)
                r(c(Pal.teja), .455f, .64f, .09f, .18f, .04f)
            }
            "cartel" -> {
                l(c(Pal.tinta), .5f, .16f, .5f, .84f, .022f)
                r(c(Pal.oliva), .16f, .22f, .68f, .17f, .02f); r(c(Pal.blanco), .23f, .29f, .54f, .03f, .01f)
                r(c(Pal.teja), .24f, .43f, .52f, .15f, .02f); r(c(Pal.blanco), .31f, .49f, .38f, .03f, .01f)
                o(c(Pal.sol), .5f, .15f, .025f)
            }
            "casa" -> {
                pol(c(Pal.teja), .16f, .44f, .5f, .14f, .84f, .44f); r(c(Color(0xFFF3E6CB)), .22f, .43f, .56f, .39f)
                r(c(Color(0xFF4F7384)), .29f, .51f, .12f, .14f, .01f); r(c(Color(0xFF4F7384)), .59f, .51f, .12f, .14f, .01f)
                r(c(Pal.oliva), .445f, .56f, .11f, .26f, .055f)
            }
            "arboles" -> {
                pol(if (apagado) Color(0xFFB3C0C1) else Color(0xFFF3E6CB), .47f, .52f, .53f, .52f, .80f, 1f, .20f, 1f)
                for ((x, y, e) in listOf(Triple(.40f, .50f, .5f), Triple(.60f, .50f, .5f), Triple(.29f, .46f, .8f), Triple(.71f, .46f, .8f), Triple(.12f, .40f, 1.2f), Triple(.88f, .40f, 1.2f))) {
                    l(c(Color(0xFF6B4A2F)), x, y, x, y + .36f * e.coerceAtMost(1.1f), .028f * e)
                    o(c(Pal.oliva), x, y - .06f, .11f * e); if (!apagado) o(Pal.hoja, x + .02f * e, y - .10f, .06f * e)
                }
            }
            "tren" -> {
                r(c(Color(0xFFF3E6CB)), .08f, .34f, .66f, .36f, .04f); r(c(Color(0xFF2F6E63)), .08f, .56f, .66f, .14f, .03f)
                for (k in 0..3) r(c(Color(0xFF4F7384)), .13f + k * .145f, .41f, .11f, .12f, .01f)
                for (k in listOf(.20f, .32f, .52f, .64f)) o(c(Pal.tinta), k, .73f, .03f)
                l(c(Pal.tinta), 0f, .79f, 1f, .79f, .012f)
                l(c(Pal.blanco), .88f, .82f, .88f, .36f, .02f)
                l(c(Pal.teja), .80f, .20f, .96f, .42f, .03f); l(c(Pal.teja), .96f, .20f, .80f, .42f, .03f)
            }
            else -> {
                r(if (apagado) Color(0xFFB3C0C1) else Pal.rio, 0f, .62f, 1f, .38f)
                for ((x, e) in listOf(.30f to 1f, .66f to .72f)) {
                    val b = .72f
                    l(c(Pal.tinta), x, b, x, b - .60f * e, .010f)
                    pol(c(Pal.blanco), x + .015f, b - .58f * e, x + .015f, b - .06f, x + .20f * e, b - .06f)
                    pol(c(Pal.sol), x - .015f, b - .48f * e, x - .015f, b - .06f, x - .13f * e, b - .06f)
                    pol(c(Pal.teja), x - .16f * e, b - .02f, x + .22f * e, b - .02f, x + .15f * e, b + .09f * e, x - .11f * e, b + .09f * e)
                }
                r(c(Color(0xFF6B4A2F)), 0f, .90f, 1f, .10f)
            }
        }
    }
}

/** Signos simples para lo que se entiende mejor sin leer. */
@Composable
fun Signo(nombre: String, modifier: Modifier, color: Color = Pal.oliva) = Canvas(modifier) {
    when (nombre) {
        "hoy" -> { pol(color, .08f, .50f, .5f, .10f, .92f, .50f); r(color, .20f, .48f, .60f, .42f, .04f) }
        "album" -> { r(color, .10f, .16f, .80f, .68f, .08f); o(Pal.niebla, .34f, .38f, .08f); pol(Pal.niebla, .18f, .74f, .48f, .48f, .60f, .58f, .70f, .50f, .82f, .74f) }
        "mapa" -> { pol(color, .08f, .20f, .36f, .10f, .64f, .22f, .92f, .12f, .92f, .82f, .64f, .92f, .36f, .80f, .08f, .90f); l(Pal.niebla, .36f, .16f, .36f, .74f, .035f); l(Pal.niebla, .64f, .28f, .64f, .86f, .035f) }
        "pasos" -> { r(color, .10f, .55f, .20f, .35f, .05f); r(color, .40f, .32f, .20f, .58f, .05f); r(color, .70f, .10f, .20f, .80f, .05f) }
        "agua" -> { r(Color(0xFF4F9DB8), .28f, .28f, .44f, .66f, .10f); r(color, .38f, .06f, .24f, .18f, .04f); r(Pal.blanco, .28f, .50f, .44f, .18f) }
        "zapatilla" -> { pol(Pal.teja, .06f, .30f, .30f, .30f, .42f, .48f, .90f, .60f, .94f, .74f, .06f, .74f); r(Pal.tinta, .04f, .72f, .92f, .12f, .05f); l(Pal.blanco, .40f, .56f, .50f, .46f, .03f); l(Pal.blanco, .52f, .60f, .62f, .50f, .03f) }
        "frenar" -> { o(Pal.teja, .5f, .5f, .46f); r(Pal.blanco, .32f, .28f, .12f, .44f, .03f); r(Pal.blanco, .56f, .28f, .12f, .44f, .03f) }
        "gota" -> { pol(Color(0xFF2F7F9C), .5f, .04f, .80f, .56f, .20f, .56f); o(Color(0xFF2F7F9C), .5f, .64f, .315f) }
        "tilde" -> { l(color, .16f, .54f, .40f, .78f, .14f); l(color, .40f, .78f, .86f, .24f, .14f) }
    }
}
