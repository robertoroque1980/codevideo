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
    @Test fun hoy() = foto("2-hoy") { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, true, false) {} } }
    private val locales get() = cargarHistorias(contexto).map { it.hallazgo }
    private val olivos = Lugar("Corrientes", 1441, listOf("Olivos", "Vicente López"))
    @Test fun camino() = foto("3-camino") { PantallaCamino(Busqueda.LISTO, olivos, 640, locales.take(2), {}, {}, {}, {}, {}) }
    @Test fun caminoSinGps() = foto("8-sin-ubicacion") { PantallaCamino(Busqueda.SIN_UBICACION, null, 0, emptyList(), {}, {}, null, {}, {}) }
    @Test fun historia() = foto("4-historia") { PantallaHistoria(locales.first { it.id == "local:provincias" }, false, true, {}, {}, {}) }
    @Test fun album() = foto("5-album") { Marco(Solapa.ALBUM, {}) { PantallaAlbum(locales.drop(3)) {} } }
    @Test fun misPasos() = foto("6-pasos") { Marco(Solapa.PASOS, {}) { PantallaPasos(pasos, hoy) {} } }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun letraGigante() = foto("7-hoy-letra-gigante") { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, true, false) {} } }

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
    @Test fun `todas las historias tienen fuente, dibujo y zona`() = cargarHistorias(contexto).forEach {
        assertTrue(it.hallazgo.id, it.hallazgo.fuente.isNotBlank() && it.hallazgo.enlace.startsWith("https://") && it.zonas.isNotEmpty())
        assertEquals("clave de calle sin acentos: ${it.calles}", it.calles, it.calles.map(Explorar::llano))
    }
    @Test fun `la escuela aparece a su altura y la provincia explica el nombre`() {
        val ids = Explorar.locales(cargarHistorias(contexto), olivos).map { it.id }
        assertEquals("local:corrientes-escuela", ids.first()); assertTrue("local:provincias" in ids)
    }
    @Test fun `el album se guarda completo y sin repetir`() {
        val h = Hallazgo("wiki:1", Tipo.LUGAR, "T", "texto", "Wikipedia", "https://x", "casa", "https://foto", 40, null)
        val a = Almacen(contexto); a.guardar(h); a.guardar(h)
        assertEquals(listOf(h.copy(metros = null)), Almacen(contexto).album())
    }
    @Test fun `wikipedia descarta desambiguaciones, vacios y homonimos ajenos`() {
        val j = """{"query":{"pages":[
            {"pageid":1,"title":"Quinta","extract":"La quinta es una residencia en Olivos, Buenos Aires.","fullurl":"https://es.wikipedia.org/wiki/Quinta",
             "coordinates":[{"lat":-34.5010,"lon":-58.48}],"thumbnail":{"source":"https://upload.wikimedia.org/a.jpg","width":900,"height":600}},
            {"pageid":2,"title":"Maipú","extract":"Maipú puede referirse a","pageprops":{"disambiguation":""}},
            {"pageid":3,"title":"Vacío","extract":""},{"title":"No existe","missing":true},
            {"pageid":4,"title":"Juan Pérez","extract":"Juan Pérez es un futbolista español."}]}}"""
        val cerca = Wikipedia.interpretar(j, Tipo.LUGAR, Punto(-34.5, -58.48))
        assertEquals(listOf("wiki:1", "wiki:4"), cerca.map { it.id })
        assertEquals(111, cerca[0].metros); assertEquals("https://upload.wikimedia.org/a.jpg", cerca[0].foto)
        assertEquals(listOf("wiki:1"), Wikipedia.interpretar(j, Tipo.CALLE, null).map { it.id })
        assertTrue(Wikipedia.interpretar("""{"batchcomplete":true}""", Tipo.LUGAR, null).isEmpty())
    }
    @Test fun `el mapa abierto entiende arboles, arquitectos y origen de calles`() {
        val j = """{"elements":[
            {"type":"node","id":1,"lat":-34.5,"lon":-58.48,"tags":{"natural":"tree","species":"Jacaranda mimosifolia"}},
            {"type":"node","id":2,"lat":-34.5,"lon":-58.48,"tags":{"natural":"tree","species":"Jacaranda mimosifolia"}},
            {"type":"way","id":3,"center":{"lat":-34.501,"lon":-58.48},"tags":{"name":"Casa X","historic":"house","architect":"Ana Paz","start_date":"1922-05"}},
            {"type":"way","id":4,"tags":{"highway":"residential","name":"Calle Y","name:etymology":"Persona Y"}},
            {"type":"node","id":5,"lat":-34.5,"lon":-58.48,"tags":{"name":"Sin datos","historic":"yes"}}]}"""
        val d = MapaAbierto.interpretar(j, Punto(-34.5, -58.48))
        assertEquals(listOf("Jacaranda mimosifolia", null, "Persona Y"), d.map { it.articulo })
        assertEquals("Cerca de acá está Casa X. Lo proyectó Ana Paz. Es de 1922.", d[1].hallazgo!!.texto)
    }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun `el boton de salir queda a la vista con letra gigante en un telefono chico`() {
        regla.setContent { Tema { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, true, false) {} } } }
        regla.onNodeWithText("Salir a caminar").assertIsDisplayed()
    }
}
