package ar.caminata.nucleo

/** Un paseo guardado en el teléfono. `id` es el momento de inicio. */
data class Recorrido(val id: Long, val pasos: Int, val minutos: Int, val puntos: List<Punto>) {
    val metros: Int get() = puntos.zipWithNext { a, b -> Explorar.metros(a, b) }.filter { it < SALTO }.sum().toInt()
    companion object {
        /** Entre dos puntos más lejanos hubo un viaje o un salto del GPS: no se camina ni se dibuja. */
        const val SALTO = 200.0
        private const val METROS_MINIMOS = 12.0
        private const val PASOS_MINIMOS = 8

        /**
         * Si la ubicación nueva se agrega al recorrido. Sentado, el GPS salta solo: tiene que haberse movido más que
         * el error del GPS y además haber dado pasos. `pasosDesde` es null si el teléfono no está contando pasos.
         */
        fun agrega(ultimo: Punto?, p: Punto, precision: Double, pasosDesde: Int?): Boolean =
            ultimo == null || (pasosDesde == null || pasosDesde >= PASOS_MINIMOS) &&
                Explorar.metros(ultimo, p) >= maxOf(METROS_MINIMOS, precision)
    }
}

/** Avisa cuando la persona dejó de caminar hace rato, por si se olvidó de terminar el paseo. */
class Quietud(inicioMs: Long) {
    /** Última vez que se movió de verdad. */
    var ultimoMovimiento = inicioMs
        private set
    private var ancla: Punto? = null
    private var pasos = 0

    fun pasos(n: Int, ahoraMs: Long) {
        pasos += n
        if (pasos >= PASOS) { pasos = 0; ultimoMovimiento = ahoraMs }
    }

    fun ubicacion(p: Punto, precision: Double, ahoraMs: Long) {
        val a = ancla
        if (a == null) ancla = p
        else if (Explorar.metros(a, p) >= METROS + precision) { ancla = p; pasos = 0; ultimoMovimiento = ahoraMs }
    }

    fun termino(ahoraMs: Long) = ahoraMs - ultimoMovimiento >= ESPERA_MS

    companion object {
        const val ESPERA_MS = 30 * 60_000L
        /** Ir a la cocina no es seguir de paseo. */
        const val PASOS = 60
        const val METROS = 50.0
    }
}
