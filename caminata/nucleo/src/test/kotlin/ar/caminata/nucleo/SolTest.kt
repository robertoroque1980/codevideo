package ar.caminata.nucleo

import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SolTest {
    private val olivos = Punto(-34.5, -58.5)
    private fun ms(t: String) = OffsetDateTime.parse("$t-03:00").toInstant().toEpochMilli()

    @Test fun `al mediodia de verano el sol esta casi arriba y en invierno bajo`() {
        // 90 - |latitud - declinación|: 78,9 en diciembre y 32,1 en junio. El mediodía solar en Olivos es cerca de las 12:53.
        assertEquals(78.9, Sol.en(olivos, ms("2026-12-21T12:52")).altura, .5)
        assertEquals(32.1, Sol.en(olivos, ms("2026-06-21T12:56")).altura, .5)
        assertEquals(.5, Sol.en(olivos, ms("2026-12-21T12:52")).avance, .02)
    }

    @Test fun `en el equinoccio sale y se pone a doce horas`() {
        assertEquals(0.0, Sol.en(olivos, ms("2026-03-20T07:01")).altura, 1.0)
        assertEquals(0.0, Sol.en(olivos, ms("2026-03-20T19:01")).altura, 1.0)
        assertTrue(Sol.en(olivos, ms("2026-03-20T08:00")).deManana)
        assertTrue(Sol.en(olivos, ms("2026-03-20T00:30")).altura < -40)
    }

    @Test fun `la luna llena y nueva caen donde deben`() {
        // Eclipse solar del 12/8/2026 (nueva) y eclipse lunar del 28/8/2026 (llena).
        val nueva = Sol.luna(ms("2026-08-12T14:46")); assertTrue(nueva < .04 || nueva > .96, "$nueva")
        assertEquals(.5, Sol.luna(ms("2026-08-28T01:13")), .04)
    }
}
