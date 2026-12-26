package ar.caminata.nucleo

import java.time.LocalDate

/** Última lectura del contador del teléfono, que acumula desde que se encendió. */
data class Lectura(val total: Long, val momentoMs: Long)

object Pasos {
    private const val UN_DIA_MS = 24 * 60 * 60 * 1000L

    /** Pasos nuevos entre dos lecturas. Contempla que el contador vuelve a cero al reiniciar. */
    fun nuevos(anterior: Lectura?, actual: Lectura): Int {
        if (anterior == null) return 0
        // Tras un día sin lecturas no se sabe a qué fecha pertenecen: no se inventan.
        if (actual.momentoMs - anterior.momentoMs > UN_DIA_MS) return 0
        val diferencia = if (actual.total >= anterior.total) actual.total - anterior.total else actual.total
        return diferencia.coerceIn(0, 60_000).toInt()
    }

    /**
     * Meta personal: un poco más de lo que la persona ya camina, nunca un número igual para todos.
     * Usa los días anteriores con registro; con menos de tres, una meta inicial baja.
     */
    fun meta(diasAnteriores: List<Int>): Int {
        val conDatos = diasAnteriores.filter { it > 0 }
        if (conDatos.size < 3) return 2000
        val promedio = conDatos.average()
        val suma = (promedio * 0.10).coerceAtMost(500.0)
        return (((promedio + suma) / 100).toInt() * 100).coerceIn(1000, 8000)
    }

    fun porcentaje(pasos: Int, meta: Int): Int = if (meta <= 0) 0 else (pasos * 100L / meta).toInt().coerceIn(0, 100)

    fun suma(porDia: Map<LocalDate, Int>, desde: LocalDate, hasta: LocalDate): Int =
        porDia.filterKeys { it in desde..hasta }.values.sum()

    /** Promedio de los días con registro dentro de los últimos siete, sin contar hoy. */
    fun promedioSemanal(porDia: Map<LocalDate, Int>, hoy: LocalDate): Int? =
        (1L..7L).mapNotNull { porDia[hoy.minusDays(it)] }.filter { it > 0 }
            .takeIf { it.size >= 3 }?.average()?.toInt()
}
