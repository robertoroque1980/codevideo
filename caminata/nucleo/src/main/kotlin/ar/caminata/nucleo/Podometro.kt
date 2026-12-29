package ar.caminata.nucleo

import kotlin.math.*

/**
 * Cuenta pasos con el movimiento del teléfono, para cuando el contador propio falta o no responde. Es aproximado:
 * busca golpes parejos, al ritmo de alguien que camina, y recién cree en ellos cuando hay varios seguidos.
 */
class Podometro {
    private var gravedad = 0.0
    private var suave = 0.0
    private var antes = 0L
    private var arriba = false
    private var ultimo = 0L
    private var seguidos = 0

    /** Aceleración en m/s². Devuelve los pasos nuevos. */
    fun agregar(ms: Long, x: Float, y: Float, z: Float): Int {
        val fuerza = sqrt((x * x + y * y + z * z).toDouble())
        val dt = ms - antes; antes = ms
        if (dt !in 0..1000) { gravedad = fuerza; suave = 0.0; arriba = false; seguidos = 0; return 0 }
        gravedad += (fuerza - gravedad) * (dt / 1000.0).coerceAtMost(1.0)
        suave += (fuerza - gravedad - suave) * (dt / 80.0).coerceAtMost(1.0)
        if (suave > GOLPE) arriba = true
        if (!arriba || suave > 0) return 0
        arriba = false
        val entre = ms - ultimo
        if (entre < MINIMO) return 0
        ultimo = ms
        seguidos = if (entre > MAXIMO) 1 else seguidos + 1
        return if (seguidos == SEGUIDOS) SEGUIDOS else if (seguidos > SEGUIDOS) 1 else 0
    }
    private companion object { const val GOLPE = .6; const val MINIMO = 280L; const val MAXIMO = 1800L; const val SEGUIDOS = 8 }
}

/** Los pasos de un paseo. Manda el contador del teléfono; el de movimiento entra solo si aquel no da señales, y nunca se suman los dos. */
class Conteo(private val hayContador: Boolean) {
    private var base: Long? = null
    private var delTelefono = 0
    private var porMovimiento = 0
    var total = 0
        private set
    /** El contador del teléfono respondió: el otro ya no hace falta. */
    val confiable get() = delTelefono > 0

    fun contador(lectura: Long): Int {
        val b = base?.takeIf { it <= lectura } ?: lectura.also { base = it }
        delTelefono = maxOf(delTelefono, (lectura - b).coerceIn(0, 200_000).toInt())
        return avanzar()
    }
    fun movimiento(n: Int): Int { porMovimiento += n; return avanzar() }

    private fun avanzar(): Int {
        val ahora = if (confiable) delTelefono else if (!hayContador || porMovimiento >= ESPERA) porMovimiento else 0
        return (ahora - total).coerceAtLeast(0).also { total += it }
    }
    private companion object { /** Pasos que se le da al contador del teléfono para despertar. */ const val ESPERA = 30 }
}
