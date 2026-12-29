package ar.caminata.nucleo

/** Pronóstico de una hora. `hora` va de 0 a 23, hora local. */
data class HoraClima(
    val hora: Int,
    val temperatura: Double,
    val sensacion: Double,
    val probLluvia: Int,
    val rafagas: Double,
    val uv: Double,
    val codigo: Int,
)

enum class Nivel { BUENO, CUIDADO, MEJOR_NO }

data class Consejo(
    val nivel: Nivel,
    val titulo: String,
    val detalle: String,
    /** Otra hora de hoy mejor que la actual, o null si no hay. */
    val mejorHora: Int?,
    /** Cuando hoy ya no conviene: la mejor hora de mañana. */
    val mejorManana: Int? = null,
)

/**
 * Umbrales prudentes elegidos para este proyecto, no una norma médica.
 * Un profesional de la salud debería revisarlos antes de publicar la app.
 */
object Clima {
    private val HORAS_DE_LUZ = 8..18

    private fun evaluar(h: HoraClima): Pair<Nivel, String> = when {
        h.codigo >= 95 -> Nivel.MEJOR_NO to "Hay tormenta."
        h.sensacion >= 32 -> Nivel.MEJOR_NO to "Hace demasiado calor."
        h.sensacion <= 2 -> Nivel.MEJOR_NO to "Hace demasiado frío."
        h.rafagas >= 50 -> Nivel.MEJOR_NO to "Hay viento muy fuerte."
        h.probLluvia >= 60 -> Nivel.MEJOR_NO to "Es probable que llueva."
        h.sensacion >= 28 -> Nivel.CUIDADO to "Hace calor. Lleve agua y busque la sombra."
        h.uv >= 6 -> Nivel.CUIDADO to "El sol está fuerte. Use gorra y protector."
        h.probLluvia >= 30 -> Nivel.CUIDADO to "Puede llover. Lleve paraguas."
        h.rafagas >= 35 -> Nivel.CUIDADO to "Hay viento. Abríguese."
        h.sensacion <= 8 -> Nivel.CUIDADO to "Está fresco. Abríguese bien."
        else -> Nivel.BUENO to "Buen momento para caminar."
    }

    /** @return null si no hay pronóstico para la hora actual: sin datos no se aconseja. */
    fun aconsejar(horas: List<HoraClima>, ahora: Int, manana: List<HoraClima> = emptyList()): Consejo? {
        val actual = horas.firstOrNull { it.hora == ahora } ?: return null
        val deNoche = ahora !in HORAS_DE_LUZ
        val (nivel, detalle) = if (deNoche) Nivel.MEJOR_NO to "Es mejor caminar con luz de día." else evaluar(actual)
        fun mejorEntre(hs: List<HoraClima>) = hs.filter { it.hora in HORAS_DE_LUZ }.map { it.hora to evaluar(it).first }
            .filter { it.second < nivel }.minWithOrNull(compareBy({ it.second }, { it.first }))?.first
        val mejor = mejorEntre(horas.filter { it.hora > ahora })
        val otroDia = if (nivel == Nivel.MEJOR_NO && mejor == null) mejorEntre(manana) else null
        val titulo = when (nivel) {
            Nivel.BUENO -> "Lindo para salir"
            Nivel.CUIDADO -> "Se puede, con cuidado"
            Nivel.MEJOR_NO -> if (mejor != null) "Mejor más tarde" else if (deNoche) "Mejor mañana" else "Hoy mejor en casa"
        }
        return Consejo(nivel, titulo, detalle, mejor, otroDia)
    }

    /** Máxima probabilidad de lluvia en las próximas tres horas, contando la actual. */
    fun lluviaProxima(horas: List<HoraClima>, ahora: Int, manana: List<HoraClima> = emptyList()): Int? =
        (horas + manana.map { it.copy(hora = it.hora + 24) }).filter { it.hora in ahora..ahora + 2 }.maxOfOrNull { it.probLluvia }
}
