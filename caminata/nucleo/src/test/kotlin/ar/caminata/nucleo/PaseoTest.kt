package ar.caminata.nucleo

import kotlin.test.*

class PaseoTest {
    private fun p(id: String, lat: Double?) =
        Parada(id, id, "", "", "", "", false, lat?.let { Punto(it, -58.48) })
    private val aca = Punto(-34.5, -58.48)

    @Test fun `un grado de latitud son 111 km`() =
        assertEquals(111_195.0, Recorrido.metros(Punto(0.0, 0.0), Punto(1.0, 0.0)), 1.0)
    @Test fun `llega a la mas cercana`() =
        assertEquals("b", Recorrido.llegada(aca, 10.0, listOf(p("a", -34.5002), p("b", -34.5001)), emptySet())?.id)
    @Test fun `no repite, no adivina con mala senal, no llega de lejos ni sin ubicacion`() {
        assertNull(Recorrido.llegada(aca, 10.0, listOf(p("a", -34.5)), setOf("a")))
        assertNull(Recorrido.llegada(aca, 90.0, listOf(p("a", -34.5)), emptySet()))
        assertNull(Recorrido.llegada(aca, 10.0, listOf(p("a", -34.501), p("b", null)), emptySet()))
    }
    @Test fun `la salud no promete de mas`() {
        assertEquals(1, Salud.para(null).size); assertEquals(2, Salud.para(4400).size); assertEquals(3, Salud.para(6000).size)
    }
}
