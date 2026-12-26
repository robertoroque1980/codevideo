package ar.caminata.nucleo

/**
 * Distingue caminar de ir en auto, colectivo, tren o bicicleta usando la velocidad.
 * Un semáforo no engaña: para volver a "a pie" hace falta ir despacio y además dar pasos.
 */
class DetectorVehiculo {
    var enVehiculo = false
        private set
    private var rapidoDesde: Long? = null
    private var rapidas = 0
    private var lento = true
    private var pasosLento = 0
    private var ultima: Pair<Long, Punto>? = null

    /** `velocidad` en m/s si el teléfono la informa; si no, se calcula entre ubicaciones. */
    fun ubicacion(ms: Long, p: Punto, velocidad: Double?): Boolean {
        val v = velocidad ?: ultima?.let { (t, q) -> if (ms - t >= 4_000) Explorar.metros(q, p) / ((ms - t) / 1000.0) else null }
        if (velocidad != null || ultima == null || ms - ultima!!.first >= 4_000) ultima = ms to p
        if (v == null) return enVehiculo
        if (v >= RAPIDO) { rapidas++; if (rapidoDesde == null) rapidoDesde = ms } else { rapidas = 0; rapidoDesde = null }
        if (rapidas >= 3 && ms - rapidoDesde!! >= 8_000) enVehiculo = true
        lento = v < LENTO
        if (!lento) pasosLento = 0
        return enVehiculo
    }

    fun pasos(n: Int): Boolean {
        if (enVehiculo && lento) {
            pasosLento += n
            if (pasosLento >= PASOS_PARA_VOLVER) { enVehiculo = false; pasosLento = 0; rapidas = 0; rapidoDesde = null }
        }
        return enVehiculo
    }

    companion object {
        /** 10,8 km/h: por encima de cualquier caminata. */
        const val RAPIDO = 3.0
        const val LENTO = 2.2
        const val PASOS_PARA_VOLVER = 20
    }
}

/** Un paseo guardado en el teléfono. `id` es el momento de inicio. */
data class Recorrido(val id: Long, val pasos: Int, val minutos: Int, val puntos: List<Punto>) {
    val metros: Int get() = puntos.zipWithNext { a, b -> Explorar.metros(a, b) }.filter { it < SALTO }.sum().toInt()
    companion object {
        /** Entre dos puntos más lejanos hubo un viaje o un salto del GPS: no se camina ni se dibuja. */
        const val SALTO = 200.0
    }
}
