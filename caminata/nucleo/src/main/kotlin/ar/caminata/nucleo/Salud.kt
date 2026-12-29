package ar.caminata.nucleo

/** `idea`: algo chico y seguro para hacer hoy con ese dato. */
data class Beneficio(val titulo: String, val texto: String, val idea: String, val fuente: String, val enlace: String)

/**
 * Solo hallazgos publicados, dichos como lo que son: resultados de grupos estudiados.
 * Nunca una promesa personal ni un porcentaje de "recuperación" de un órgano.
 * Donde el estudio es chico o solo muestra una relación, el texto lo dice.
 */
object Salud {
    private fun pubmed(id: Int) = "https://pubmed.ncbi.nlm.nih.gov/$id/"

    private val paraTodos = listOf(
        Beneficio(
            "Caminar mirando alegra", "Un grupo de personas mayores salió a caminar 15 minutos por semana buscando algo que las asombrara. Con las semanas sintieron más alegría que quienes caminaron sin esa consigna.",
            "Busque hoy algo que nunca había notado en su cuadra.", "Sturm y otros, revista Emotion, 2020", pubmed(32955293),
        ),
        Beneficio(
            "La memoria también camina", "Personas de unos 67 años hicieron ejercicio aeróbico tres veces por semana durante un año. El hipocampo, clave para la memoria, les creció un 2 %. En quienes solo elongaron se achicó.",
            "Al volver, cuente en voz alta tres cosas que vio.", "Erickson y otros, revista PNAS, 2011", "https://pmc.ncbi.nlm.nih.gov/articles/PMC3041121/",
        ),
        Beneficio(
            "Un respiro para la espalda", "Adultos recién recuperados de un dolor de cintura, de 54 años en promedio, siguieron un plan de caminatas y consejos con un kinesiólogo. El dolor tardó en volver unos 208 días, contra 112 en quienes no lo hicieron.",
            "Sume de a poco. En el estudio, quienes caminaron tuvieron más molestias en las piernas.", "Estudio WalkBack, The Lancet, 2024", pubmed(38908392),
        ),
        Beneficio(
            "Baja un poco la presión", "Al juntar 73 estudios con gente de 16 a 84 años, caminar bajó la máxima en promedio unos 4 milímetros: como pasar de 14 a 13,6. Es poco, pero suma. No reemplaza al tratamiento.",
            "Si se toma la presión, anótela también los días que camina.", "Revisión Cochrane, 2021", pubmed(33630309),
        ),
        Beneficio(
            "Después de comer rinde más", "En un estudio muy chico, con diez personas mayores, caminar 15 minutos después de cada comida ayudó a controlar el azúcar en sangre durante el día.",
            "Pruebe una vuelta corta después de almorzar, si no hace calor.", "DiPietro y otros, Diabetes Care, 2013", pubmed(23761134),
        ),
        Beneficio(
            "Pasos y memoria a futuro", "Entre 78.000 adultos de 40 a 79 años, quienes daban unos 3.800 pasos por día tuvieron menos demencia que quienes caminaban menos. Con más pasos la diferencia crecía, hasta unos 9.800. Es una relación, no prueba la causa.",
            "Reparta los pasos en dos salidas cortas.", "Del Pozo Cruz y otros, JAMA Neurology, 2022", "https://pmc.ncbi.nlm.nih.gov/articles/PMC9449869/",
        ),
        Beneficio(
            "¿Caminar gasta las rodillas?", "En mayores de 50 con artrosis de rodilla, quienes caminaban como ejercicio tuvieron menos dolor nuevo frecuente. A quienes ya tenían dolor frecuente, no se les fue por caminar. Es una relación, no prueba la causa.",
            "Elija piso parejo y calzado cómodo. Si duele, pare.", "Lo y otros, Arthritis & Rheumatology, 2022", pubmed(35673832),
        ),
        Beneficio(
            "Un poco ya cuenta para el ánimo", "En 15 investigaciones, los adultos que hacían la mitad de la actividad recomendada tuvieron un 18 % menos de riesgo de depresión que los inactivos. Es una relación, no prueba la causa.",
            "Un día sin ganas, alcanza con llegar hasta la esquina.", "Pearce y otros, JAMA Psychiatry, 2022", pubmed(35416941),
        ),
        Beneficio(
            "Dos horas de verde por semana", "En una encuesta a casi 20.000 personas de Inglaterra, quienes pasaban al menos dos horas semanales en la naturaleza contaban más a menudo buena salud y bienestar. Daba igual en una salida o en varias. Es una relación, no prueba la causa.",
            "Elija hoy la vereda con más árboles.", "White y otros, Scientific Reports, 2019", "https://doi.org/10.1038/s41598-019-44097-3",
        ),
        Beneficio(
            "Seguir andando por su cuenta", "En un estudio con 1.635 personas de 70 a 89 años que ya andaban con dificultad, un programa de caminata y ejercicios ayudó a que menos gente dejara de poder caminar cuatro cuadras.",
            "Camine hoy cuatro cuadras a su ritmo, con pausas si las necesita.", "Estudio LIFE, revista JAMA, 2014", pubmed(24866862),
        ),
    )
    private val pasos4400 = Beneficio(
        "Su constancia", "Mujeres de 72 años en promedio que daban unos 4.400 pasos por día tuvieron menor mortalidad que las que daban unos 2.700.",
        "Usted ya anda por esos pasos. Sosténgalo.", "Lee y otros, JAMA Internal Medicine, 2019", pubmed(31141585),
    )
    private val pasos6000 = Beneficio(
        "Hasta dónde conviene", "En mayores de 60, el riesgo de muerte fue bajando con más pasos, hasta unos 6.000 a 8.000 por día. No hace falta llegar a 10.000.",
        "Usted ya está en esa zona. No necesita exigirse más.", "Paluch y otros, The Lancet Public Health, 2022", pubmed(35247352),
    )

    /** `promedio` es el promedio diario de la última semana; null si todavía no hay datos. Los dos de pasos altos solo a quien ya los da: que no desanimen. */
    fun para(promedio: Int?): List<Beneficio> = paraTodos + listOfNotNull(pasos4400.takeIf { (promedio ?: 0) >= 4400 }, pasos6000.takeIf { (promedio ?: 0) >= 6000 })

    /** El dato del día; `otro` avanza a pedido de la persona. */
    fun elDe(dia: Long, otro: Int, datos: List<Beneficio>) = datos[(dia + otro).mod(datos.size)]
}
