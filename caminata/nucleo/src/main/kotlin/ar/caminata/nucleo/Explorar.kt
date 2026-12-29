package ar.caminata.nucleo

import java.text.Normalizer
import kotlin.math.*

data class Punto(val lat: Double, val lon: Double)

/** Dónde está la persona, según el servicio de ubicación del teléfono. */
data class Lugar(val calle: String?, val numero: Int?, val zonas: List<String>)

enum class Tipo { LOCAL, LUGAR, CALLE, ARBOL, ZONA, DATO }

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
    /** De qué calle habla, o sobre cuál queda; y a qué altura, si es de un lugar preciso. */
    val calle: String? = null,
    val altura: Int? = null,
    /** La indicación que se muestra: en vivo durante el paseo, la dirección en el álbum. */
    val donde: String? = null,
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
            .sortedByDescending { it.desde != null }.map { it.hallazgo.copy(calle = lugar.calle, altura = lugar.numero.takeIf { _ -> it.desde != null }) }
    }

    private val AREA = Regex("^[^.]{0,160}?\\bes (la |el |una |un )(\\w+ )?(ciudad|localidad|barrio|partido|municipio|pueblo|region|conurbano)\\b")

    /** Un barrio o una avenida entera figuran en el mapa como un punto, pero no están "a dos cuadras": se cuentan como lo que son. */
    fun clasificar(h: Hallazgo, calle: String?): Hallazgo {
        if (h.tipo != Tipo.LUGAR) return h
        val nombre = h.titulo.substringBefore(" (")
        return when {
            AREA.containsMatchIn(llano(h.texto)) -> h.copy(tipo = Tipo.ZONA, punto = null, metros = null)
            Regex("^(avenida|calle|pasaje|diagonal|bulevar|boulevard) ").containsMatchIn(llano(nombre)) || Guia.misma(nombre, calle) ->
                h.copy(tipo = Tipo.CALLE, punto = null, metros = null, calle = nombre)
            else -> h
        }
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
