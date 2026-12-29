package ar.caminata.nucleo

import kotlin.math.*
import kotlin.random.Random
import kotlin.test.*

class PodometroTest {
    /** Una señal cada 20 ms: gravedad, más un golpe por paso con su rebote, más temblor. */
    private fun contar(segundos: Int, ritmo: Double, golpe: Double, temblor: Double = .25): Int {
        val p = Podometro(); val r = Random(3); var n = 0
        for (i in 0 until segundos * 50) {
            val t = i / 50.0; val f = 2 * PI * ritmo * t
            n += p.agregar(5000 + i * 20L, 0f, (9.81 + golpe * sin(f) + golpe * .35 * sin(2 * f + 1) + temblor * (r.nextDouble() * 2 - 1)).toFloat(), .5f)
        }
        return n
    }
    @Test fun `cuenta caminando normal y despacio`() {
        assertEquals(180.0, contar(100, 1.8, 2.5).toDouble(), 9.0); assertEquals(120.0, contar(100, 1.2, 1.4).toDouble(), 6.0)
    }
    @Test fun `quieto, en la mano o en un auto no cuenta`() {
        assertEquals(0, contar(100, 1.0, 0.0)); assertEquals(0, contar(60, .2, .5)); assertEquals(0, contar(3, 1.8, 2.5), "unos pocos golpes no son caminar")
    }
    @Test fun `nunca suma los dos contadores`() {
        val c = Conteo(true); assertEquals(0, c.contador(5000)); assertEquals(0, c.movimiento(20))
        assertEquals(35, c.movimiento(15), "el del teléfono no despierta"); assertEquals(0, c.contador(5030)); assertEquals(35, c.total)
        assertEquals(5, c.contador(5040)); assertEquals(0, c.movimiento(100)); assertEquals(40, c.total)
    }
    @Test fun `sin contador en el telefono arranca enseguida`() { assertEquals(8, Conteo(false).movimiento(8)) }
}
