package ar.caminata.nucleo

import kotlin.math.abs
import kotlin.test.*

class RecorridoTest {
    private val p = Punto(-34.5, -58.48)
    @Test fun `el recorrido no suma los saltos`() {
        val r = Recorrido(0, 0, 0, listOf(p, Punto(-34.5009, -58.48), Punto(-34.6, -58.48)))
        assertEquals(100, r.metros)
    }
    @Test fun `el mapa va y vuelve`() {
        val q = Mapa.aPunto(Mapa.aMundo(p, 17), 17)
        assertTrue(abs(q.lat - p.lat) < 1e-9 && abs(q.lon - p.lon) < 1e-9)
        val m = Mapa.aMundo(Punto(0.0, 0.0), 1); assertEquals(256.0, m.x, 1e-6); assertEquals(256.0, m.y, 1e-6)
        assertEquals(listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1), Mapa.visibles(m, 100.0, 100.0, 1))
    }
}
