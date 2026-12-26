package ar.caminata.nucleo

import kotlin.math.*

data class Punto(val lat: Double, val lon: Double)

data class Parada(
    val id: String,
    val nombre: String,
    val dibujo: String,
    val historia: String,
    val fuente: String,
    val enlace: String,
    /** true solo cuando una persona leyó la fuente original y confirmó el texto. */
    val verificada: Boolean,
    val punto: Punto?,
)

object Recorrido {
    const val RADIO_METROS = 35.0
    private const val PRECISION_MAXIMA = 40.0

    fun metros(a: Punto, b: Punto): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
        return 2 * 6_371_000.0 * asin(sqrt(h))
    }

    /** Parada nueva a la que se llegó, o null. Una ubicación imprecisa no desbloquea nada. */
    fun llegada(aca: Punto, precision: Double, paradas: List<Parada>, yaVisitadas: Set<String>): Parada? {
        if (precision > PRECISION_MAXIMA) return null
        return paradas
            .filter { it.id !in yaVisitadas && it.punto != null }
            .map { it to metros(aca, it.punto!!) }
            .filter { it.second <= RADIO_METROS }
            .minByOrNull { it.second }?.first
    }
}
