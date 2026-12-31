package ar.caminata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import ar.caminata.nucleo.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Imágenes para Google Play, en `build/ficha`: 1080 x 1920, sacadas de las pantallas verdaderas con datos de ejemplo.
 * El mapa sale de `build/teselas` si está; si no, queda vacío. Ver docs/tienda.md.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w432dp-h768dp-400dpi")
class FichaTest {
    @get:Rule val regla = createAndroidComposeRule<ComponentActivity>()
    private val contexto get() = ApplicationProvider.getApplicationContext<Context>()
    private val hoy = LocalDate.of(2026, 12, 26)
    private val pasos = (0L..9L).associate { hoy.minusDays(it) to listOf(1840, 3100, 2700, 0, 3900, 2200, 3300, 2950, 1800, 2600)[it.toInt()] }
    private val clima = EstadoClima.Listo(Consejo(Nivel.BUENO, "Lindo para salir", "Buen momento para caminar.", null), HoraClima(10, 21.0, 21.0, 5, 9.0, 3.0, 0), 5, 10)
    // Una caminata de ejemplo por la calle Corrientes, en Olivos.
    private val esquinas = listOf(650 to 860, 690 to 837, 750 to 801, 812 to 767, 870 to 733, 905 to 712)
        .map { (x, y) -> Mapa.aPunto(Mundo(22118 * 256.0 + x, 39466 * 256.0 + y), 16) }
    private val recorrido = Recorrido(1, 1240, 17, esquinas)
    private val locales get() = cargarHistorias(contexto).map { it.hallazgo }
    private val conPunto get() = locales.filter { "Corrientes" in it.titulo || "Corrientes" in it.texto }.take(2).mapIndexed { i, h -> h.copy(punto = esquinas[1 + i * 3]) }

    private fun foto(nombre: String, luz: Luz = Luz.dia, c: @Composable () -> Unit): Pair<Int, Int> {
        File("build/teselas").listFiles()?.forEach { val (x, y) = it.nameWithoutExtension.split("-").map(String::toInt); it.copyTo(Teselas.archivo(contexto, 16, x, y), true) }
        regla.setContent { Tema(luz, c) }
        repeat(10) { Thread.sleep(60); regla.waitForIdle() }
        val vista = regla.activity.window.decorView
        val imagen = Bitmap.createBitmap(vista.width, vista.height, Bitmap.Config.ARGB_8888)
        regla.runOnUiThread { vista.draw(Canvas(imagen)) }
        File("build/ficha/$nombre.png").apply { parentFile!!.mkdirs() }.outputStream().use { imagen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return vista.width to vista.height
    }
    private val telefono = 1080 to 1920

    @Test fun hoy() = assertEquals(telefono, foto("1-hoy") { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, null, false) {} } })
    @Test fun camino() = assertEquals(telefono, foto("2-camino") { PantallaCamino(Busqueda.LISTO, Lugar("Corrientes", 1441, listOf("Olivos", "Vicente López")), recorrido, esquinas.last(), null, conPunto, {}, {}, {}, {}, {}) })
    @Test fun historia() = assertEquals(telefono, foto("3-historia") { PantallaHistoria(locales.first { it.id == "local:corrientes-escuela" }, false, true, {}, {}, {}) })
    @Test fun mapa() = assertEquals(telefono, foto("4-mapa") { Marco(Solapa.MAPA, {}) { PantallaMapa(esquinas.last(), listOf(recorrido), esquinas, conPunto, it) {} } })
    @Test fun misPasos() = assertEquals(telefono, foto("5-pasos") { Marco(Solapa.PASOS, {}) { PantallaPasos(pasos, hoy) {} } })
    @Test @Config(sdk = [34], qualifiers = "w512dp-h250dp-xhdpi")
    fun portada() = assertEquals(1024 to 500, foto("portada", Luz.de(Sol(3.0, .97), .3, .3f, false)) {
        Fondo {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
                val sombra = Letra.titular.copy(color = Color.White, shadow = Shadow(Color(0xAA000000), blurRadius = 18f))
                Text("Andares", style = sombra.copy(fontSize = 64.sp, lineHeight = 72.sp))
                Text("Historias al caminar", style = sombra.copy(fontSize = 28.sp, lineHeight = 36.sp))
            }
        }
    })
    @Test fun `la politica se lee entera y vuelve`() {
        val texto = cargarPrivacidad(contexto)
        assertTrue(texto.first().first); assertTrue(texto.none { "{" in it.second }); assertTrue(texto.count { it.first } > 8)
        foto("privacidad") { PantallaPrivacidad(texto) {} }
    }
}
