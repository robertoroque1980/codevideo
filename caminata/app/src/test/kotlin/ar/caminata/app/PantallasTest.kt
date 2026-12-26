package ar.caminata.app

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import ar.caminata.nucleo.*
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class PantallasTest {
    @get:Rule val regla = createAndroidComposeRule<ComponentActivity>()
    private val contexto get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val hoy = LocalDate.of(2026, 12, 26)
    private val pasos = (0L..9L).associate { hoy.minusDays(it) to listOf(1840, 3100, 2700, 0, 3900, 2200, 3300, 2950, 1800, 2600)[it.toInt()] }
    private val clima = EstadoClima.Listo(
        Consejo(Nivel.CUIDADO, "Se puede, con cuidado", "Hace calor. Lleve agua y busque la sombra.", 18), HoraClima(10, 27.0, 29.0, 20, 15.0, 5.0, 0), 20, 10,
    )

    private fun foto(nombre: String, c: @Composable () -> Unit) {
        regla.setContent { Tema(c) }
        val f = File("build/pantallas/$nombre.png").apply { parentFile!!.mkdirs() }
        regla.waitForIdle()
        val vista = regla.activity.window.decorView
        val imagen = Bitmap.createBitmap(vista.width, vista.height, Bitmap.Config.ARGB_8888)
        regla.runOnUiThread { vista.draw(Canvas(imagen)) }
        f.outputStream().use { imagen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f.length() > 5_000)
    }

    @Test fun bienvenida() = foto("1-bienvenida") { PantallaBienvenida {} }
    @Test fun hoy() = foto("2-hoy") { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, cargarPaseo(contexto), 2, true, false) {} } }
    @Test fun paseo() = foto("3-paseo") { PantallaPaseo(cargarPaseo(contexto), setOf("maipu", "escuela"), 640, 0, {}, {}) }
    @Test fun historia() = foto("4-historia") { PantallaHistoria(cargarPaseo(contexto).paradas.last(), false, true, {}, {}, {}) }
    @Test fun album() = foto("5-album") { Marco(Solapa.ALBUM, {}) { PantallaAlbum(cargarPaseo(contexto), setOf("maipu", "escuela")) {} } }
    @Test fun misPasos() = foto("6-pasos") { Marco(Solapa.PASOS, {}) { PantallaPasos(pasos, hoy) {} } }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun letraGigante() = foto("7-hoy-letra-gigante") { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, cargarPaseo(contexto), 2, true, false) {} } }

    @Test fun `el almacen suma y sobrevive a reabrir`() {
        val dia = LocalDate.of(2026, 1, 5)
        assertEquals(0, Almacen(contexto).registrar(5000, 0, dia))
        assertEquals(120, Almacen(contexto).registrar(5120, 60_000, dia))
        assertEquals(120, Almacen(contexto).pasosPorDia()[dia])
    }
    @Test fun `el clima incompleto no se rellena`() {
        val j = """{"hourly":{"time":["2026-12-26T09:00","2026-12-26T10:00"],"temperature_2m":[20.5,21],"apparent_temperature":[20,21],
            "precipitation_probability":[null,35],"wind_gusts_10m":[10,12],"uv_index":[3,4],"weather_code":[1,3]}}"""
        assertEquals(listOf(HoraClima(10, 21.0, 21.0, 35, 12.0, 4.0, 3)), ClimaRemoto.interpretar(j))
    }
    @Test fun `todas las historias tienen fuente`() =
        cargarPaseo(contexto).paradas.forEach { assertTrue(it.id, it.fuente.isNotBlank() && it.enlace.startsWith("https://")) }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun `el boton de salir queda a la vista con letra gigante en un telefono chico`() {
        regla.setContent { Tema { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, cargarPaseo(contexto), 2, true, false) {} } } }
        regla.onNodeWithText("Salir a caminar").assertIsDisplayed()
    }
}
