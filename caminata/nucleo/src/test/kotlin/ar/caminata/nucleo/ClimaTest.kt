package ar.caminata.nucleo

import kotlin.test.*

class ClimaTest {
    private fun h(hora: Int, sens: Double = 20.0, lluvia: Int = 0, raf: Double = 10.0, uv: Double = 2.0, cod: Int = 0) =
        HoraClima(hora, sens, sens, lluvia, raf, uv, cod)

    @Test fun `dia templado conviene salir`() = assertEquals(Nivel.BUENO, Clima.aconsejar(listOf(h(10)), 10)!!.nivel)

    @Test fun `calor fuerte recomienda la primera hora buena`() {
        val c = Clima.aconsejar(listOf(h(13, 36.0), h(16, 30.0), h(17, 24.0), h(18, 23.0)), 13)!!
        assertEquals(Nivel.MEJOR_NO, c.nivel); assertEquals(17, c.mejorHora); assertEquals("Mejor más tarde", c.titulo)
    }
    @Test fun `calor todo el dia no manda a salir`() {
        val c = Clima.aconsejar((13..18).map { h(it, 36.0) }, 13)!!
        assertNull(c.mejorHora); assertEquals("Hoy mejor en casa", c.titulo)
    }
    @Test fun `tormenta gana aunque la temperatura sea linda`() =
        assertEquals(Nivel.MEJOR_NO, Clima.aconsejar(listOf(h(10, cod = 95)), 10)!!.nivel)
    @Test fun `de noche no se sugiere salir ni una hora nocturna`() {
        val c = Clima.aconsejar(listOf(h(21), h(22), h(23)), 21)!!
        assertEquals("Mejor mañana", c.titulo); assertNull(c.mejorHora)
    }
    @Test fun `si hoy ya no se puede, dice la mejor hora de manana`() {
        val c = Clima.aconsejar(listOf(h(21)), 21, listOf(h(8, 33.0), h(9, 24.0), h(10, 24.0)))!!
        assertNull(c.mejorHora); assertEquals(9, c.mejorManana)
        assertNull(Clima.aconsejar(listOf(h(21)), 21, listOf(h(9, 36.0)))!!.mejorManana)
        assertNull(Clima.aconsejar(listOf(h(10)), 10, listOf(h(9)))!!.mejorManana)
        assertEquals(80, Clima.lluviaProxima(listOf(h(23)), 23, listOf(h(0, lluvia = 80))))
    }
    @Test fun `de madrugada sugiere la manana`() = assertEquals(8, Clima.aconsejar((5..12).map { h(it) }, 5)!!.mejorHora)
    @Test fun `sin datos no aconseja`() { assertNull(Clima.aconsejar(emptyList(), 10)); assertNull(Clima.lluviaProxima(emptyList(), 10)) }
    @Test fun `lluvia mira tres horas`() =
        assertEquals(40, Clima.lluviaProxima(listOf(h(10), h(12, lluvia = 40), h(13, lluvia = 90)), 10))
}
