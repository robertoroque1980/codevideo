package ar.caminata.app

import android.Manifest
import android.app.Application
import android.location.Location
import androidx.test.core.app.ApplicationProvider
import ar.caminata.nucleo.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/** Una caminata entera, paso a paso, por un plano de prueba: qué dice la app y cuándo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaseoTest {
    private fun p(x: Int, y: Int) = Punto(-34.51 + y / 111_195.0, -58.49 + x / (111_195.0 * Math.cos(Math.toRadians(34.51))))
    private val vias = listOf(
        Via("Córdoba", listOf(p(-300, 0), p(0, 0), p(100, 0), p(400, 0))),
        Via("Francisco Borges", listOf(p(100, 300), p(100, 0), p(100, -400))),
    )
    private fun lugar(id: String, x: Int, y: Int, calle: String, altura: Int) = Hallazgo(id, Tipo.LUGAR, id, "Texto de $id. ".repeat(5), "f", "https://x", "casa", punto = p(x, y), calle = calle, altura = altura)
    private fun PaseoService.poner(campo: String, v: Any?) = PaseoService::class.java.getDeclaredField(campo).apply { isAccessible = true }.set(this, v)

    private fun caminar(lugares: List<Hallazgo>, camino: List<Punto>): List<String> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val s = Robolectric.buildService(PaseoService::class.java).create().startCommand(0, 1).get()
        EnPaseo.lugar = Lugar("Córdoba", 2900, listOf("Olivos")); EnPaseo.estado = Busqueda.NADA
        s.poner("vias", vias); s.poner("pendientes", lugares)
        val paso = mutableListOf<String>(); var antes: Pair<String?, String?> = null to null
        camino.forEach { q ->
            s.poner("ultimaBusqueda", q) // Sin red: se prueba solo la guía.
            ShadowSystemClock.advanceBy(Duration.ofSeconds(5)); Voz.callar()
            s.onLocationChanged(Location("gps").apply { latitude = q.lat; longitude = q.lon; accuracy = 6f })
            val ahora = EnPaseo.historia?.id to EnPaseo.invitacion?.id
            if (ahora.second != null && ahora.second != antes.second) paso += "propone ${ahora.second}"
            if (ahora.first != null && ahora.first != antes.first) paso += "cuenta ${ahora.first}: ${EnPaseo.historia!!.donde}"
            antes = ahora
        }
        s.onDestroy()
        return paso
    }
    private val derecho = (-150..350 step 7).map { p(it, 2) }

    @Test fun `caminando derecho cuenta cada cosa al pasar y no antes`() = assertEquals(
        listOf(
            "cuenta uno: Acá, sobre la calle Córdoba, a la altura del 2800, a su izquierda",
            "cuenta dos: Acá, sobre la calle Córdoba, a la altura del 3100, a su derecha",
        ),
        caminar(listOf(lugar("dos", 250, -15, "Córdoba", 3150), lugar("uno", 0, 15, "Córdoba", 2850), lugar("lejos", 115, -300, "Francisco Borges", 1200)), derecho).map { it.substringBefore(", apenas") },
    )

    private val sur = listOf(lugar("casa", 115, -300, "Francisco Borges", 1200), lugar("b", 115, -340, "Francisco Borges", 1240), lugar("c", 85, -320, "Francisco Borges", 1231), lugar("d", 115, -200, "Francisco Borges", 1100))

    @Test fun `con lo justo cuenta los lugares y nada mas, y se acuerda`() {
        val app = ApplicationProvider.getApplicationContext<Application>(); Almacen(app).medida = Medida.JUSTO
        val r = caminar(listOf(lugar("uno", 0, 15, "Córdoba", 2850)), derecho)
        assertEquals(r.toString(), 1, r.size); assertNull(EnPaseo.breve); assertEquals(Medida.JUSTO, EnPaseo.medida)
        assertEquals("no propone desvíos", 0, caminar(sur, derecho).size)
        PaseoService.medir(app, Medida.MEDIO); assertEquals(Medida.MEDIO, Almacen(app).medida)
    }

    @Test fun `si se junta mucho propone doblar, y al llegar lo cuenta`() {
        val r = caminar(sur, (-150..98 step 7).map { p(it, 2) } + (0..340 step 7).map { p(100, -it) } + List(20) { p(100, -340) })
        assertTrue(r.toString(), r[0].startsWith("propone")); assertEquals(r.toString(), 1, r.count { it.startsWith("propone") })
        assertEquals(r.toString(), setOf("casa", "b", "c", "d"), r.drop(1).map { it.removePrefix("cuenta ").substringBefore(":") }.toSet())
        assertTrue(r.toString(), r.drop(1).all { "Acá, " in it && "Francisco Borges" in it })
    }
    @Test fun `si sigue de largo retira la propuesta y no insiste`() {
        assertEquals(1, caminar(sur, derecho).size); assertNull(EnPaseo.invitacion)
    }

    private val breves = mutableListOf<String>()
    @Test fun `sin internet ni lugares igual acompana dos veces por cuadra, sin repetir`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val s = Robolectric.buildService(PaseoService::class.java).create().startCommand(0, 1).get()
        EnPaseo.lugar = Lugar("Córdoba", 2900, listOf("Olivos")); EnPaseo.estado = Busqueda.NADA
        s.poner("vias", listOf(Via("Córdoba", (-3..5).map { p(it * 100, 0) })) + (-3..5).map { Via("Cruce $it", listOf(p(it * 100, 100), p(it * 100, 0), p(it * 100, -100))) })
        var antes: String? = null; val donde = mutableListOf<Int>()
        for (x in -290..490 step 6) {
            val q = p(x, 2); s.poner("ultimaBusqueda", q); ShadowSystemClock.advanceBy(Duration.ofSeconds(6)); Voz.callar()
            s.onLocationChanged(Location("gps").apply { latitude = q.lat; longitude = q.lon; accuracy = 6f })
            EnPaseo.breve?.id?.takeIf { it != antes }?.let { breves += it; donde += x; antes = it }
        }
        assertNull(EnPaseo.historia); assertEquals("$breves", breves.size, breves.toSet().size)
        for (c in -2..4) assertTrue("cuadra $c: $donde", donde.count { it in c * 100..c * 100 + 99 } >= 2)
        assertEquals("el album queda para las historias", 0, Almacen(app).album().size); assertEquals(breves, Almacen(app).dichos)
        s.onDestroy()
    }
    @Test fun `las curiosidades guardadas son cortas, alegres y con fuente`() {
        val c = cargarCuriosidades(ApplicationProvider.getApplicationContext<Application>())
        assertTrue(c.size >= 18); assertEquals(c.size, c.map { it.id }.toSet().size)
        c.forEach { assertTrue(it.titulo, it.texto.length in 60..Compania.LARGO && Compania.alegre(it.texto) && it.enlace.startsWith("https://") && it.fuente.isNotBlank()) }
    }
    @Test fun `entiende los nombres de varias calles en un pedido, y las efemerides`() {
        val j = """{"query":{"redirects":[{"from":"Sáenz Peña","to":"Roque Sáenz Peña"}],"pages":[{"pageid":7,"title":"Roque Sáenz Peña","extract":"Roque Sáenz Peña fue un abogado y político argentino."},{"title":"Malaver","missing":true}]}}"""
        val n = Wikipedia.deNombres(j, listOf("Sáenz Peña", "Malaver")); assertEquals(setOf("saenz pena"), n.keys); assertEquals("wiki:7", n["saenz pena"]!!.id)
        val e = Wikipedia.deEfemerides("""{"events":[{"year":1968,"text":"en Buenos Aires (Argentina), el Club Vélez Sarsfield se consagra campeón por primera vez."},{"year":1976,"text":"en Buenos Aires, la dictadura secuestra a un sindicalista argentino muy conocido."}]}""", java.time.LocalDate.of(2026, 12, 29))
        assertEquals(1, e.size); assertEquals("1968", e[0].titulo); assertTrue(e[0].enlace.endsWith("29_de_diciembre")); assertTrue(e[0].texto, e[0].texto.startsWith("en Buenos Aires, el Club"))
    }

    private fun golpe(s: PaseoService, tipo: Int, ms: Long, vararg v: Float) = s.onSensorChanged(
        org.robolectric.shadows.SensorEventBuilder.newBuilder().setSensor(org.robolectric.shadows.ShadowSensor.newInstance(tipo)).setTimestamp(ms * 1_000_000).setValues(v).build())

    @Test fun `si el contador del telefono no responde, cuenta por movimiento, y si despierta no duplica`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val s = Robolectric.buildService(PaseoService::class.java).create().startCommand(0, 1).get()
        s.poner("conteo", Conteo(true))
        val a = Almacen(app); fun hoy() = a.pasosPorDia().values.sum()
        golpe(s, android.hardware.Sensor.TYPE_STEP_COUNTER, 0, 9000f); assertEquals(0, EnPaseo.pasos)
        for (i in 0 until 3000) golpe(s, android.hardware.Sensor.TYPE_ACCELEROMETER, 5000 + i * 20L, 0f, (9.81 + 2.5 * Math.sin(2 * Math.PI * 1.8 * i / 50.0)).toFloat(), 0f)
        assertEquals(108.0, EnPaseo.pasos.toDouble(), 6.0); assertEquals(EnPaseo.pasos, hoy())
        golpe(s, android.hardware.Sensor.TYPE_STEP_COUNTER, 70_000, 9120f); assertEquals(120, EnPaseo.pasos); assertEquals(120, hoy())
        s.onDestroy()
    }
}
