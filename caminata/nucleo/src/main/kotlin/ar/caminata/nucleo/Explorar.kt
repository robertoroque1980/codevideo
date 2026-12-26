package ar.caminata.nucleo

import java.text.Normalizer
import kotlin.math.*

data class Punto(val lat: Double, val lon: Double)

/** Dónde está la persona, según el servicio de ubicación del teléfono. */
data class Lugar(val calle: String?, val numero: Int?, val zonas: List<String>)

enum class Tipo { LOCAL, LUGAR, CALLE, ARBOL }

/** Algo para contar. El texto viene siempre de una fuente: la app no redacta historia por su cuenta. */
data class Hallazgo(
    val id: String,
    val tipo: Tipo,
    val titulo: String,
    val texto: String,
    val fuente: String,
    val enlace: String,
    val dibujo: String,
    val foto: String? = null,
    val metros: Int? = null,
    /** Advertencia para mostrar junto al texto, por ejemplo si el origen de un nombre es solo probable. */
    val aviso: String? = null,
    /** Dónde queda, o dónde se contó. Sirve para marcarlo en el mapa. */
    val punto: Punto? = null,
)

/** Historia escrita a mano para una calle. Sin `zonas` coincidentes no se usa: hay calles homónimas en otros barrios. */
data class HistoriaLocal(
    val calles: List<String>, val desde: Int?, val hasta: Int?, val zonas: List<String>, val hallazgo: Hallazgo,
)

object Explorar {
    const val METROS_ENTRE_BUSQUEDAS = 50.0
    const val METROS_ENTRE_HISTORIAS = 120.0
    const val PRECISION_MAXIMA = 50.0
    const val LARGO_MAXIMO = 480
    private val RELLENO = setOf(
        "av", "avda", "avenida", "calle", "pasaje", "pje", "blvd", "bv", "boulevard", "diagonal",
        "gral", "general", "dr", "doctor", "cnel", "coronel", "cap", "capitan", "tte", "teniente",
        "pte", "presidente", "ing", "ingeniero", "alte", "almirante", "gdor", "gob", "gobernador", "int", "intendente", "prof",
    )

    fun metros(a: Punto, b: Punto): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
        return 2 * 6_371_000.0 * asin(sqrt(h))
    }

    /** Unos 11 metros: alcanza para saber la calle sin mandar una posición exacta. */
    fun redondear(p: Punto) = Punto(round(p.lat * 1e4) / 1e4, round(p.lon * 1e4) / 1e4)

    fun debeBuscar(ultima: Punto?, aca: Punto, precision: Double) =
        precision <= PRECISION_MAXIMA && (ultima == null || metros(ultima, aca) >= METROS_ENTRE_BUSQUEDAS)

    /** Las historias automáticas se espacian para no hablar sin parar. */
    fun puedeContar(ultimaHistoria: Punto?, aca: Punto) =
        ultimaHistoria == null || metros(ultimaHistoria, aca) >= METROS_ENTRE_HISTORIAS

    private val NUMEROS = listOf("dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince")

    /** Para la voz: con el teléfono en el bolsillo no se ve la distancia. Null si está al lado. */
    fun lejania(metros: Int?): String? {
        if (metros == null || metros < 150) return null
        return "A unas ${NUMEROS[((metros + 50) / 100 - 2).coerceAtMost(NUMEROS.lastIndex)]} cuadras de acá"
    }

    fun llano(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex(" +"), " ").trim()

    /** "Av. Gral. San Martín" → "San Martín": el nombre, sin tipo de calle ni grado. */
    fun nombrePropio(calle: String): String = calle.split(' ', '.').filter { it.isNotBlank() }
        .dropWhile { llano(it) in RELLENO }.joinToString(" ")

    fun locales(historias: List<HistoriaLocal>, lugar: Lugar): List<Hallazgo> {
        val calle = llano(lugar.calle ?: return emptyList()).split(' ')
        val zonas = lugar.zonas.map(::llano)
        return historias.filter { h ->
            h.zonas.any { it in zonas } &&
                h.calles.any { c -> calle.containsAll(c.split(' ')) } &&
                (h.desde == null || (lugar.numero != null && lugar.numero in h.desde..(h.hasta ?: Int.MAX_VALUE)))
        }
            // Lo que ocurre a una altura precisa va antes que lo que vale para toda la calle.
            .sortedByDescending { it.desde != null }.map { it.hallazgo }
    }

    /** Nuevos, sin repetir: primero la historia local, después lo que está cerca, el nombre de la calle y los árboles. */
    fun ordenar(todos: List<Hallazgo>, contados: Set<String>): List<Hallazgo> = todos
        .filter { it.id !in contados && it.texto.length >= 40 }
        .distinctBy { it.id }
        .sortedWith(compareBy({ it.tipo }, { it.metros ?: 0 }))

    /** Corta en el final de una oración para que la voz no quede a mitad de frase. */
    fun recortar(texto: String): String {
        val limpio = texto.replace(Regex("\\[[^]]*]|\\([^()]*\\)"), "").replace(Regex("\\s+"), " ").replace(Regex(" ([,.;:])"), "$1").trim()
        if (limpio.length <= LARGO_MAXIMO) return limpio
        // Un punto cierra oración solo tras una palabra de tres letras o más: "J. M." o "Dr." no cuentan.
        val fin = Regex("(?<=[\\p{L}\\d]{3})\\.(?= \\p{Lu})").findAll(limpio.take(LARGO_MAXIMO + 1)).lastOrNull()?.range?.first
        return if (fin != null) limpio.take(fin + 1) else limpio.take(LARGO_MAXIMO).substringBeforeLast(' ') + "…"
    }

    private val ARGENTINA = Regex("argentin|buenos aires|rio de la plata|virreinato|provincias unidas|san isidro|vicente lopez")

    /** Un artículo con el mismo nombre que la calle solo sirve si tiene relación con el país. */
    fun esDelPais(texto: String) = ARGENTINA.containsMatchIn(llano(texto))
}
