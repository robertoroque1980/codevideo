package ar.caminata.app

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import ar.caminata.nucleo.*
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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

    private fun foto(nombre: String, luz: Luz = Luz.dia, c: @Composable () -> Unit) {
        regla.setContent { Tema(luz, c) }
        val f = File("build/pantallas/$nombre.png").apply { parentFile!!.mkdirs() }
        repeat(8) { Thread.sleep(60); regla.waitForIdle() } // Las imágenes del mapa se leen en otro hilo.
        val vista = regla.activity.window.decorView
        val imagen = Bitmap.createBitmap(vista.width, vista.height, Bitmap.Config.ARGB_8888)
        regla.runOnUiThread { vista.draw(Canvas(imagen)) }
        f.outputStream().use { imagen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f.length() > 5_000)
    }

    @Test fun bienvenida() = foto("1-bienvenida") { PantallaBienvenida {} }
    @Test fun registro() = foto("1b-registro") { PantallaRegistro(null, { _, _, _ -> }, {}) }
    @Test fun registroMisDatos() = foto("1c-mis-datos") { PantallaRegistro(Persona("x", "Ejemplo", 76, "Olivos", hoy), { _, _, _ -> }, {}, {}) }
    @Test fun `el registro pide lo que falta y guarda limpio`() {
        var r: Triple<String, Int, String>? = null
        regla.setContent { Tema { PantallaRegistro(null, { n, e, z -> r = Triple(n, e, z) }, {}) } }
        val boton = regla.onNodeWithText("Acepto y me registro")
        boton.performClick(); regla.onNodeWithText("Falta su nombre.").assertExists()
        regla.onNodeWithContentDescription("Su nombre").performTextInput(" Ana ")
        regla.onNodeWithContentDescription("Su edad").performTextInput("7")
        boton.performClick(); regla.onNodeWithText("Revise su edad.").assertExists(); assertNull(r)
        regla.onNodeWithContentDescription("Su edad").performTextReplacement("76")
        regla.onNodeWithContentDescription("Su barrio").performTextInput("Olivos")
        boton.performClick(); assertEquals(Triple("Ana", 76, "Olivos"), r)
    }
    @Test fun `el registro reintenta, avisa una vez por dia y se borra`() {
        val a = Almacen(contexto); val enviados = mutableListOf<org.json.JSONObject>(); var codigo = 0
        fun va(d: LocalDate = hoy) = Registro.sincronizar(a, d, "demo") { enviados += org.json.JSONObject(it).getJSONArray("writes").getJSONObject(0); codigo }
        va(); assertEquals("sin aceptar no se manda nada", 0, enviados.size)
        a.registrarPersona("Ana", 76, "Olivos", hoy)
        va(); assertTrue("sin conexión queda pendiente", a.registroPendiente)
        codigo = 200; va(); va(); assertEquals(2, enviados.size)
        assertEquals(setOf("nombre", "edad", "zona", "alta", "ultimoUso", "version"), enviados[1].getJSONObject("update").getJSONObject("fields").keys().asSequence().toSet())
        va(hoy.plusDays(1)); assertTrue(enviados[2].getJSONObject("currentDocument").getBoolean("exists"))
        codigo = 0; a.borrarPersona(); va(); assertNotNull(a.porBorrar)
        codigo = 200; va(); assertNull(a.porBorrar); assertTrue(enviados.last().getString("delete").contains("/personas/"))
        a.registrarPersona("Ana", 76, "Olivos", hoy); va(); codigo = 403; va(hoy.plusDays(3))
        val n = enviados.size; va(hoy.plusDays(3)); assertEquals("borrada desde el panel: no insiste", n, enviados.size); assertFalse(a.registroPendiente)
    }
    @Test fun `el paseo olvidado se cierra y se guarda solo`() {
        org.robolectric.Shadows.shadowOf(contexto as android.app.Application).grantPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.POST_NOTIFICATIONS)
        val s = org.robolectric.Robolectric.buildService(PaseoService::class.java).create().startCommand(0, 1)
        val reloj = org.robolectric.shadows.ShadowLooper.shadowMainLooper()
        reloj.idleFor(java.time.Duration.ofMinutes(28)); assertTrue(EnPaseo.activo); assertNull(EnPaseo.cerradoSolo)
        EnPaseo.camino = recorrido.puntos
        reloj.idleFor(java.time.Duration.ofMinutes(4)); assertNotNull(EnPaseo.cerradoSolo)
        EnPaseo.cerradoSolo = null; EnPaseo.inicio -= 45 * 60_000L // La pantalla ya mostró el resumen; lo guardado no cambia.
        assertTrue(org.robolectric.Shadows.shadowOf(s.get()).isStoppedBySelf)
        s.destroy(); assertFalse(EnPaseo.activo)
        assertEquals(listOf(0), Almacen(contexto).recorridos().map { it.minutos })
        EnPaseo.cerradoSolo = null; EnPaseo.camino = emptyList()
    }
    @Test fun `elige la voz mas cercana y natural`() {
        fun v(n: String, pais: String, calidad: Int, red: Boolean, vararg f: String) = android.speech.tts.Voice(n, java.util.Locale("es", pais), calidad, 200, red, f.toSet())
        val r = hablantes(listOf(
            v("es-es-x-eea-local", "ES", 500, false), v("es-US-language", "US", 400, false), v("es-us-x-sfb-local", "US", 400, false),
            v("es-us-x-sfb-network", "US", 400, true), v("es-us-x-esd-local", "US", 300, false),
            v("es-ar-x-falta-local", "AR", 500, false, "notInstalled"), android.speech.tts.Voice("en-us-x-a-local", java.util.Locale.US, 500, 200, false, emptySet()),
        ))
        assertEquals(listOf("es-us-x-sfb", "es-us-x-esd", "es-US-language", "es-es-x-eea"), r.map { it.nombre })
        assertEquals("es-us-x-sfb-network", r[0].conRed?.name); assertEquals("es-us-x-sfb-local", r[0].guardada?.name); assertNull(r[1].conRed)
    }
    @Test fun `la voz dice todo y sabe cuando termina`() {
        // La voz es una sola para toda la app: otra prueba pudo dejarla prendida.
        mapOf("motor" to null, "lista" to false).forEach { (n, v) -> Voz::class.java.getDeclaredField(n).apply { isAccessible = true }.set(Voz, v) }
        Voz.decir(contexto, listOf("Primera historia.", "Segunda historia."))
        val reloj = org.robolectric.shadows.ShadowLooper.shadowMainLooper(); reloj.idle()
        val tts = org.robolectric.Shadows.shadowOf(org.robolectric.shadows.ShadowTextToSpeech.getLastTextToSpeechInstance())
        org.robolectric.shadows.ShadowTextToSpeech.addLanguageAvailability(java.util.Locale("es", "US"))
        tts.onInitListener.onInit(android.speech.tts.TextToSpeech.SUCCESS); reloj.idle()
        assertTrue(Voz.disponible); assertEquals(listOf("Primera historia.", "Segunda historia."), tts.spokenTextList.takeLast(2))
        reloj.idle(); assertFalse("al terminar vuelve el botón Escuchar", Voz.hablando)
        Voz.callar()
    }
    @Test fun hoy() = foto("2-hoy") { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, null, false) {} } }
    private val atardecer = Luz.de(Sol(3.0, .97), .3, .3f, false)
    private val noche = Luz.de(Sol(-30.0, 1.0), .4, .1f, false)
    @Test fun hoyAtardecer() = foto("2b-hoy-atardecer", atardecer) { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, null, false) {} } }
    @Test fun hoyNoche() = foto("2c-hoy-noche", noche) { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, null, false) {} } }
    @Test fun misPasosNoche() = foto("6c-pasos-noche", noche) { Marco(Solapa.PASOS, {}) { PantallaPasos(pasos, hoy) {} } }
    @Test fun registroNoche() = foto("1d-registro-noche", noche) { PantallaRegistro(null, { _, _, _ -> }, {}) }
    @Test fun historiaConFoto() {
        val url = "https://prueba/foto.jpg"; val f = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        Canvas(f).drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 1200f, 800f, 0xFF2F6E9C.toInt(), 0xFFD98A4A.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        java.io.File(java.io.File(contexto.filesDir, "fotos").apply { mkdirs() }, url.hashCode().toUInt().toString(16)).outputStream().use { f.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        foto("4b-historia-foto") { PantallaHistoria(locales.first().copy(foto = url), false, true, {}, {}, {}) }
    }
    private val locales get() = cargarHistorias(contexto).map { it.hallazgo }
    private val olivos = Lugar("Corrientes", 1441, listOf("Olivos", "Vicente López"))
    private val recorrido = Recorrido(1, 640, 9, (0..9).map { Punto(-34.5080 + it * .0003, -58.4830 + it * .0004) })
    private val conPunto get() = locales.take(2).mapIndexed { i, h -> h.copy(punto = recorrido.puntos[2 + i * 4]) }
    /** Teselas de mentira con manzanas y calles: la app las toma de la copia guardada. */
    private fun mapaDePrueba() = (Mapa.aMundo(recorrido.puntos[5], 16)).let { c ->
        for (x in -3..3) for (y in -4..4) {
            val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888); val l = Canvas(b)
            l.drawColor(0xFFF2EFE9.toInt()); val t = android.graphics.Paint().apply { color = 0xFFD9D0C9.toInt() }
            for (i in 0..2) for (k in 0..2) l.drawRect(i * 85f + 9, k * 85f + 9, i * 85f + 78, k * 85f + 78, t)
            Teselas.archivo(contexto, 16, (c.x / 256).toInt() + x, (c.y / 256).toInt() + y).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    @Test fun mapa() { mapaDePrueba(); foto("6b-mapa") { Marco(Solapa.MAPA, {}) { PantallaMapa(recorrido.puntos.last(), listOf(recorrido), recorrido.puntos, conPunto, it) {} } } }
    @Test fun resumen() { mapaDePrueba(); foto("9-resumen") { PantallaResumen(recorrido, conPunto, false, true, {}, {}) } }
    @Test fun `el recorrido se guarda en el telefono`() {
        Almacen(contexto).guardar(recorrido); assertEquals(listOf(recorrido), Almacen(contexto).recorridos())
    }
    @Test fun camino() = mapaDePrueba().let { foto("3-camino") { PantallaCamino(Busqueda.LISTO, olivos, recorrido, recorrido.puntos.last(), null, conPunto, {}, {}, {}, {}, {}) } }
    @Test fun caminoConDesvio() = mapaDePrueba().let { foto("3b-camino-desvio") { PantallaCamino(Busqueda.NADA, olivos, recorrido, recorrido.puntos.last(), locales[6].copy(donde = "Más adelante, en una cuadra, doblando a la derecha por la calle Malaver, a tres cuadras, a su izquierda"), emptyList(), {}, {}, {}, {}, {}) } }
    @Test @Config(sdk = [34], qualifiers = "w400dp-h850dp-xhdpi") fun caminoConDato() = mapaDePrueba().let { foto("3c-camino-dato") { PantallaCamino(Busqueda.NADA, olivos, recorrido, recorrido.puntos.last(), null, emptyList(), {}, {}, {}, {}, {}, breve = cargarCuriosidades(contexto).first { it.id == "dato:zorzal" }, sonido = Sonido.BACH, medida = Medida.MEDIO) } }
    @Test fun historiaEnCamino() = foto("4c-historia-en-camino") { PantallaHistoria(locales.first { it.id == "local:corrientes-escuela" }.copy(donde = "Acá, sobre la calle Corrientes, a la altura del 1400, a su derecha"), false, true, {}, {}, {}) }
    @Test fun caminoSinGps() = foto("8-sin-ubicacion") { PantallaCamino(Busqueda.SIN_UBICACION, null, Recorrido(0, 0, 0, emptyList()), null, null, emptyList(), {}, {}, {}, {}, {}) }
    @Test fun historia() = foto("4-historia") { PantallaHistoria(locales.first { it.id == "local:provincias" }, false, true, {}, {}, {}) }
    @Test fun album() = foto("5-album") { Marco(Solapa.ALBUM, {}) { PantallaAlbum(locales.drop(3), false, true, {}, {}) {} } }
    @Test @Config(sdk = [34], qualifiers = "w400dp-h1500dp-xhdpi") fun misPasosEntera() = foto("6d-pasos-entera") { Marco(Solapa.PASOS, {}) { PantallaPasos(pasos, hoy) {} } }
    @Test fun misPasosSinPermiso() = foto("6e-pasos-sin-permiso") { Marco(Solapa.PASOS, {}) { PantallaPasos(emptyMap(), hoy, avisoPasos = "Falta un permiso para contar sus pasos.", alPermiso = {}) {} } }
    @Test fun misPasos() = foto("6-pasos") { Marco(Solapa.PASOS, {}) { PantallaPasos(pasos, hoy) {} } }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun letraGigante() = foto("7-hoy-letra-gigante") { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, null, false) {} } }

    @Test fun `el almacen suma y sobrevive a reabrir`() {
        val dia = LocalDate.of(2026, 1, 5)
        assertEquals(0, Almacen(contexto).registrar(5000, 0, dia))
        assertEquals(120, Almacen(contexto).registrar(5120, 60_000, dia))
        assertEquals(120, Almacen(contexto).pasosPorDia()[dia])
    }
    private val respuesta = """{"utc_offset_seconds":-10800,"current":{"time":"2026-12-26T10:15","interval":900,"temperature_2m":26.4,"apparent_temperature":29.1,"weather_code":3,"cloud_cover":85,"wind_gusts_10m":18.0},
        "hourly":{"time":["2026-12-26T09:00","2026-12-26T10:00","2026-12-26T11:00","2026-12-27T09:00"],"temperature_2m":[20.5,21,22,23],"apparent_temperature":[20,21,22,23],
        "precipitation_probability":[null,35,40,10],"wind_gusts_10m":[10,12,12,9],"uv_index":[3,4,5,2],"weather_code":[1,3,3,0]}}"""
    @Test fun `el clima incompleto no se rellena y lo de ahora manda mientras es fresco`() {
        val p = ClimaRemoto.interpretar(respuesta, 0L); val m = 60_000L
        assertEquals(listOf(10, 11), p.horas[hoy]!!.map { it.hora }) // La de las 9 vino sin lluvia: se descarta.
        val ya = p.estado(hoy.atTime(10, 20), 5 * m) as EstadoClima.Listo
        assertEquals(HoraClima(10, 26.4, 29.1, 35, 18.0, 4.0, 3), ya.actual); assertEquals(40, ya.lluvia); assertEquals(85, ya.nubes)
        // Una hora después y sin señal: usa lo previsto para las 11 y avisa que es viejo pasada la hora y media.
        val luego = p.estado(hoy.atTime(11, 50), 95 * m) as EstadoClima.Listo
        assertEquals(22.0, luego.actual.temperatura, .0); assertTrue(luego.viejo); assertNull(luego.nubes)
        assertEquals(EstadoClima.SinDatos, p.estado(hoy.atTime(23, 0), 13 * 60 * m)); assertEquals(EstadoClima.SinDatos, p.estado(hoy.plusDays(3).atTime(10, 0), 5 * m))
    }
    @Test fun `el clima se pide solo cuando hace falta`() {
        val m = 60_000L; val p = ClimaRemoto.interpretar(respuesta, 1000 * m)
        assertTrue(ClimaRemoto.conviene(null, 1000 * m, 0, 0)); assertFalse(ClimaRemoto.conviene(p, 1010 * m, 0, 1000 * m)); assertTrue(ClimaRemoto.conviene(p, 1031 * m, 0, 1000 * m))
        assertFalse(ClimaRemoto.conviene(null, 1003 * m, 3, 1000 * m)); assertTrue(ClimaRemoto.conviene(null, 1004 * m, 3, 1000 * m)); assertEquals(30L, ClimaRemoto.espera(40))
        val a = Almacen(contexto); a.zonaClima = Punto(-34.51, -58.49); assertNull(a.pronostico)
        a.guardarPronostico(respuesta, a.zonaClima, 7L); assertEquals(7L, a.pronostico!!.tomado)
        assertTrue(runCatching { a.guardarPronostico("<html>error</html>", a.zonaClima, 9L) }.isFailure); assertEquals(7L, a.pronostico!!.tomado)
        a.zonaClima = Punto(-34.9, -57.9); assertNull("cambió de zona", a.pronostico)
    }
    @Test fun `todas las historias tienen fuente, dibujo y zona`() = cargarHistorias(contexto).forEach {
        assertTrue(it.hallazgo.id, it.hallazgo.fuente.isNotBlank() && it.hallazgo.enlace.startsWith("https://") && it.zonas.isNotEmpty())
        assertEquals("clave de calle sin acentos: ${it.calles}", it.calles, it.calles.map(Explorar::llano))
    }
    @Test fun `la escuela aparece a su altura y la provincia explica el nombre`() {
        val ids = Explorar.locales(cargarHistorias(contexto), olivos).map { it.id }
        assertEquals("local:corrientes-escuela", ids.first()); assertTrue("local:provincias" in ids)
        for (c in listOf("Rioja", "La Rioja", "Entre Ríos", "Catamarca"))
            assertEquals(c, listOf("local:provincias"), Explorar.locales(cargarHistorias(contexto), Lugar(c, null, listOf("Olivos"))).map { it.id })
    }
    @Test fun `el album se guarda completo y sin repetir`() {
        val h = Hallazgo("wiki:1", Tipo.LUGAR, "T", "texto", "Wikipedia", "https://x", "casa", "https://foto", 40, null, Punto(-34.5, -58.4), donde = "Sobre la avenida Maipú")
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
        assertEquals("En el mapa que arman los vecinos figura Casa X. Lo proyectó Ana Paz. Es de 1922.", d[1].hallazgo!!.texto)
    }
    @Test fun `lee el trazado de las calles`() {
        val v = MapaAbierto.trazado("""{"elements":[{"type":"way","id":1,"nodes":[1,2],"geometry":[{"lat":-34.5,"lon":-58.48},{"lat":-34.501,"lon":-58.48}],"tags":{"highway":"primary","name":"Avenida Maipú"}},
            {"type":"way","id":2,"geometry":[{"lat":-34.5,"lon":-58.48},null],"tags":{"name":"Corta"}},{"type":"way","id":3,"tags":{"name":"Sin trazado"}}]}""")
        assertEquals(listOf(Via("Avenida Maipú", listOf(Punto(-34.5, -58.48), Punto(-34.501, -58.48)))), v)
    }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun `el boton de salir queda a la vista con letra gigante en un telefono chico`() {
        regla.setContent { Tema { Marco(Solapa.HOY, {}) { PantallaHoy(clima, pasos, hoy, 2, null, false) {} } } }
        regla.onNodeWithText("Salir a caminar").assertIsDisplayed()
    }
}
