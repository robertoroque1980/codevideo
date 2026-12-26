package ar.caminata.nucleo

data class Beneficio(val titulo: String, val texto: String, val fuente: String, val enlace: String)

/**
 * Solo hallazgos publicados, dichos como lo que son: resultados de grupos estudiados.
 * Nunca una promesa personal ni un porcentaje de "recuperación" de un órgano.
 */
object Salud {
    val movilidad = Beneficio(
        "Sus piernas",
        "En un estudio con personas de 70 a 89 años, las que siguieron un programa de caminata y ejercicios " +
            "perdieron menos la capacidad de caminar cuatro cuadras.",
        "Estudio LIFE, revista JAMA, 2014",
        "https://pubmed.ncbi.nlm.nih.gov/24866862/",
    )
    val pasos4400 = Beneficio(
        "Su constancia",
        "Mujeres de 72 años en promedio que daban unos 4.400 pasos por día tuvieron menor mortalidad " +
            "que las que daban unos 2.700.",
        "Lee y otros, JAMA Internal Medicine, 2019",
        "https://pubmed.ncbi.nlm.nih.gov/31141585/",
    )
    val pasos6000 = Beneficio(
        "Su salud general",
        "En mayores de 60, el riesgo de muerte fue bajando con más pasos, hasta unos 6.000 a 8.000 por día. " +
            "No hace falta llegar a 10.000.",
        "Paluch y otros, The Lancet Public Health, 2022",
        "https://pubmed.ncbi.nlm.nih.gov/35247352/",
    )

    /** `promedio` es el promedio diario de la última semana; null si todavía no hay datos. */
    fun para(promedio: Int?): List<Beneficio> = buildList {
        add(movilidad)
        if (promedio != null && promedio >= 4400) add(pasos4400)
        if (promedio != null && promedio >= 6000) add(pasos6000)
    }
}
