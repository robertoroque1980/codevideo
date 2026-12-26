package ar.caminata.nucleo

import java.time.LocalDate
import kotlin.test.*

class PasosTest {
    private val min = 60_000L
    @Test fun `primera lectura no regala pasos`() = assertEquals(0, Pasos.nuevos(null, Lectura(90_000, 0)))
    @Test fun `suma la diferencia`() = assertEquals(150, Pasos.nuevos(Lectura(1000, 0), Lectura(1150, min)))
    @Test fun `reinicio del telefono`() = assertEquals(80, Pasos.nuevos(Lectura(9000, 0), Lectura(80, min)))
    @Test fun `mas de un dia sin lectura no inventa`() =
        assertEquals(0, Pasos.nuevos(Lectura(0, 0), Lectura(20_000, 25 * 60 * min)))
    @Test fun `meta inicial baja y meta personal`() {
        assertEquals(2000, Pasos.meta(listOf(5000)))
        assertEquals(1000, Pasos.meta(listOf(300, 400, 500)))
        assertEquals(3300, Pasos.meta(listOf(3000, 3000, 3000)))
        assertEquals(8000, Pasos.meta(listOf(12000, 12000, 12000)))
    }
    @Test fun `porcentaje no pasa de cien`() { assertEquals(100, Pasos.porcentaje(9000, 2000)); assertEquals(0, Pasos.porcentaje(5, 0)) }
    @Test fun `promedio no cuenta hoy y pide tres dias`() {
        val hoy = LocalDate.of(2026, 12, 26)
        assertNull(Pasos.promedioSemanal(mapOf(hoy to 9000, hoy.minusDays(1) to 100), hoy))
        assertEquals(200, Pasos.promedioSemanal((1L..3L).associate { hoy.minusDays(it) to (it * 100).toInt() } + (hoy to 9000), hoy))
    }
}
