package ar.caminata.nucleo

/** Un paseo guardado en el teléfono. `id` es el momento de inicio. */
data class Recorrido(val id: Long, val pasos: Int, val minutos: Int, val puntos: List<Punto>) {
    val metros: Int get() = puntos.zipWithNext { a, b -> Explorar.metros(a, b) }.filter { it < SALTO }.sum().toInt()
    companion object {
        /** Entre dos puntos más lejanos hubo un viaje o un salto del GPS: no se camina ni se dibuja. */
        const val SALTO = 200.0
    }
}
