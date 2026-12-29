package ar.caminata.nucleo

import kotlin.math.*

/** Dónde está el sol. `altura` en grados sobre el horizonte; `avance` va de 0 (amanecer) a 1 (atardecer). */
data class Sol(val altura: Double, val avance: Double) {
    val deManana get() = avance < .5

    companion object {
        /** Fórmula corta del Almanaque Astronómico: error menor a un grado, de sobra para dibujar la luz. */
        fun en(p: Punto, milisegundos: Long): Sol {
            val r = PI / 180
            val d = milisegundos / 86_400_000.0 + 2440587.5 - 2451545.0
            val g = (357.529 + 0.98560028 * d) * r
            val l = (280.459 + 0.98564736 * d + 1.915 * sin(g) + 0.020 * sin(2 * g)) * r
            val e = 23.439 * r
            val declinacion = asin(sin(e) * sin(l))
            val ascension = atan2(cos(e) * sin(l), cos(l)) / r
            val horario = (280.46061837 + 360.98564736629 * d + p.lon - ascension).mod(360.0).let { if (it > 180) it - 360 else it }
            val lat = p.lat * r
            val altura = asin(sin(lat) * sin(declinacion) + cos(lat) * cos(declinacion) * cos(horario * r)) / r
            val medioDia = acos((-tan(lat) * tan(declinacion)).coerceIn(-1.0, 1.0)) / r
            return Sol(altura, ((horario / medioDia.coerceAtLeast(1.0) + 1) / 2).coerceIn(0.0, 1.0))
        }

        /** Edad de la luna: 0 nueva, 0,5 llena, 1 nueva otra vez. */
        fun luna(milisegundos: Long): Double = ((milisegundos / 86_400_000.0 - 10962.7597) / 29.530588).mod(1.0)
    }
}
