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

    private fun a(metros: Double) = Punto(p.lat + metros / 111_195, p.lon)
    @Test fun `sentado no suma metros`() {
        assertTrue(Recorrido.agrega(null, p, 40.0, 0))
        assertFalse(Recorrido.agrega(p, a(30.0), 10.0, 0), "saltó el GPS sin dar pasos")
        assertFalse(Recorrido.agrega(p, a(30.0), 40.0, 50), "el salto es menor que el error")
        assertTrue(Recorrido.agrega(p, a(15.0), 10.0, 20))
        assertTrue(Recorrido.agrega(p, a(15.0), 10.0, null), "sin contador alcanza con moverse")
    }
    @Test fun `el paseo olvidado termina a la media hora`() {
        val q = Quietud(0); val min = 60_000L
        q.ubicacion(p, 10.0, 0); q.ubicacion(a(100.0), 10.0, 10 * min)
        q.pasos(20, 20 * min); q.ubicacion(a(130.0), 10.0, 25 * min)
        assertFalse(q.termino(39 * min)); assertTrue(q.termino(40 * min)); assertEquals(10 * min, q.ultimoMovimiento)
        q.pasos(45, 41 * min); assertFalse(q.termino(60 * min), "volvió a caminar")
    }
    @Test fun `la voz dice lo que queda lejos`() {
        assertNull(Explorar.lejania(null)); assertNull(Explorar.lejania(149))
        assertEquals("A unas dos cuadras de acá", Explorar.lejania(150))
        assertEquals("A unas diez cuadras de acá", Explorar.lejania(1010))
        assertEquals("A unas quince cuadras de acá", Explorar.lejania(1500))
    }
}
