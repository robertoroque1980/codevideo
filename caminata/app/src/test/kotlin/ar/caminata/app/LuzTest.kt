package ar.caminata.app

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import ar.caminata.nucleo.Sol
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LuzTest {
    private fun luz(altura: Double, avance: Double = .5, nubes: Float = .25f, lluvia: Boolean = false) = Luz.de(Sol(altura, avance), .3, nubes, lluvia)
    private fun contraste(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + .05f) / (minOf(a.luminance(), b.luminance()) + .05f)

    @Test fun `todo texto se lee sobre el vidrio a cualquier hora y con cualquier fondo`() {
        for (h in -30..85) luz(h.toDouble()).let { l ->
            for (atras in listOf(Color.Black, Color.White)) for (v in listOf(l.vidrio, l.vidrioCargado)) {
                val fondo = v.compositeOver(atras)
                for (f in listOf(fondo, l.capa.compositeOver(fondo))) for ((n, c) in listOf("tinta" to l.tinta, "suave" to l.suave, "acento" to l.acento, "alerta" to l.alerta))
                    assertTrue("$n a $h° sobre $atras: ${contraste(c, f)}", contraste(c, f) >= 4.5f)
            }
            assertTrue(contraste(l.boton, l.botonTinta) >= 7f); assertTrue(contraste(l.campo, l.suave) >= 7f)
        }
    }

    @Test fun `las medidas respetan la cuadricula de 8`() {
        val fuera = File("src/main/kotlin/ar/caminata/app/Pantallas.kt").readLines().flatMap { r -> Regex("""(\d+)f?\.dp""").findAll(r).map { it.groupValues[1].toInt() to r.trim() } }.filter { it.first % 8 != 0 }
        assertEquals(emptyList<Any>(), fuera)
        for (e in listOf(Letra.nota, Letra.cuerpo, Letra.titulo, Letra.titular, Letra.cifra)) assertEquals(0f, e.lineHeight.value % 8, 0f)
    }

    @Test fun `el reflejo del agua cae debajo del sol y no hay huecos en los arboles`() {
        val l = luz(9.0, .1); val m = Materia.de(l, 530, 1150); val a = m.agua.asAndroidBitmap()
        fun claridad(x: Int) = (x - 25..x + 25).sumOf { i -> (0 until a.height).sumOf { a.getPixel(i, it) shr 16 and 255 } }
        val sol = (Foco.solX(l) * a.width).toInt()
        assertTrue(claridad(sol) > claridad(60) * 1.05)
        for (c in listOf(m.arbol, m.jacaranda)) for (x in 140..260) for (y in 140..260) assertEquals(255, c.asAndroidBitmap().getPixel(x, y) ushr 24)
        assertSame("la misma luz no se calcula dos veces", m, Materia.de(l, 530, 1150))
    }

    @Test fun `el paisaje cambia con el dia`() {
        val casos = listOf(
            "a-amanecer" to luz(1.0, .02), "b-manana" to luz(22.0, .2), "c-mediodia" to luz(76.0, .5, .1f), "d-tarde" to luz(9.0, .9),
            "e-atardecer" to luz(.5, .99, .4f), "f-crepusculo" to luz(-6.0, 1.0), "g-noche" to luz(-35.0, 1.0, .1f), "h-lluvia" to luz(40.0, .4, 1f, true),
        )
        val hoja = Bitmap.createBitmap(4 * 540, 2 * 1160, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(hoja)
        val tonos = casos.mapIndexed { i, (_, l) ->
            val b = ImageBitmap(530, 1150)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(530f, 1150f)) { paisaje(l, Materia.de(l, 530, 1150)) }
            c.drawBitmap(b.asAndroidBitmap(), i % 4 * 540f, i / 4 * 1160f, null)
            b.asAndroidBitmap().getPixel(265, 40)
        }
        File("build/pantallas").mkdirs(); File("build/pantallas/luz.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals("cada momento tiene su cielo", casos.size, tonos.toSet().size)
    }
}
