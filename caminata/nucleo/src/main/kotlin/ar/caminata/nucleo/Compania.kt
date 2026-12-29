package ar.caminata.nucleo

import kotlin.math.roundToInt

/** El tramo entre dos esquinas por el que va: metros ya andados desde la anterior y cuánto falta para la próxima. */
data class Cuadra(val id: String, val desde: Double?, val hasta: Double?, val esquina: String?)

/** Cuándo toca decir algo: al empezar la cuadra, al llegar a la esquina, o porque se caminó mucho en silencio. */
enum class Momento { INICIO, FIN, SILENCIO }

/** Cuánto quiere escuchar. Los cuidados por el calor o el sol se dicen siempre. */
enum class Medida(val nombre: String, val aviso: String) {
    JUSTO("Lo justo", "Le cuento lo justo: solo las historias de las calles y los lugares por donde pasa."),
    MEDIO("Intermedio", "Le cuento una cosa por cuadra."),
    COMPLETO("Completo", "Le cuento todo: algo al empezar cada cuadra y algo al llegar a la esquina."),
}

/** Lleva la cuenta para que cada cuadra tenga algo al principio y algo al final, sin encimar. */
class Turnos {
    private val hechos = mutableSetOf<String>()
    private var ultimo: Punto? = null
    private var cuadra: Cuadra? = null

    fun toca(p: Punto, c: Cuadra?, medida: Medida = Medida.COMPLETO): Momento? {
        cuadra = c
        if (medida == Medida.JUSTO) return null
        val andado = ultimo?.let { Explorar.metros(it, p) } ?: return Momento.INICIO.takeIf { c == null || parte(c) == Momento.INICIO } ?: Momento.SILENCIO
        if (andado < SEPARACION) return null
        // Una por cuadra: se espera a la esquina, que es lo más propio, salvo que ya haya oído algo en este tramo.
        val una = medida == Medida.MEDIO
        val m = c?.let(::parte)?.takeIf { if (una) it == Momento.FIN && c.id !in hechos else clave(c, it) !in hechos }
        return m ?: Momento.SILENCIO.takeIf { andado >= (if (c == null) MEDIA_CUADRA else MUCHO_SILENCIO) * if (una) 2 else 1 }
    }

    /** Se dijo algo, sea lo que sea: ese turno ya está. */
    fun hecho(p: Punto) { ultimo = p; cuadra?.let { c -> hechos += c.id; parte(c)?.let { hechos += clave(c, it) } } }

    private fun clave(c: Cuadra, m: Momento) = "${c.id}:$m"
    private fun parte(c: Cuadra): Momento? {
        val mitad = if (c.desde != null && c.hasta != null) (c.desde + c.hasta) / 2 else 50.0
        return when {
            c.hasta != null && c.hasta <= minOf(ANTES_DE_LA_ESQUINA, mitad) -> Momento.FIN
            c.desde != null && c.desde >= DESPUES_DE_CRUZAR && c.desde < minOf(mitad, 70.0) -> Momento.INICIO
            else -> null
        }
    }
    private companion object {
        const val SEPARACION = 25.0; const val MEDIA_CUADRA = 50.0; const val MUCHO_SILENCIO = 90.0
        /** Termina de hablar antes de que tenga que cruzar, y no arranca mientras cruza. */
        const val ANTES_DE_LA_ESQUINA = 50.0; const val DESPUES_DE_CRUZAR = 12.0
    }
}

/** Lo que se cuenta entre historia e historia. Siempre de una fuente, siempre corto y nunca algo triste. */
object Compania {
    const val LARGO = 260
    private val TRISTE = Regex(
        "\\b(muer|murio|matar|mato |matan|asesin|dictad|dictator|golpe|guerra|batalla|combat|fusil|ejecut|secuestr|conden|juicio|indult|terror|atentad|bomba\\b|bombas|bombard|incendi|" +
            "accident|choc(a|o|an) |hund|tragedi|catastrof|terremoto|sismo|inundac|erupcion|epidemi|pandemi|masacr|matanza|victim|desaparecid|tortur|pres[oa]s?\\b|carcel|deten|derroc|junta militar|" +
            "fallec|suicid|violen|violac|crisis|hambre|huelga|represi|reprim|ejercito|invas|invad|nazi|naufrag|explo(sion|ta)|herid|ataca|ataque|atac|esclav|crimen|criminal|genocid|sangr|decapit|ahorc|" +
            "exili|destierr|expuls|rebeli|subleva|tropas|soldado|misil|arma nuclear|nuclear|enferm|cancer|estrella(n|do)? contra|deceso|viud|huerfan|entierr|sepult|ultima vez)")
    private val LINDO = Regex("inaugur|estren|fund(a|o|an|aron)\\b|publica|descubr|inventa|patent|primer|campeon|crea(n|cion)?\\b|premio|nace|declara|patrimonio")
    private val CERCA = Regex("argentin|buenos aires|rio de la plata|vicente lopez|olivos")

    fun alegre(texto: String) = !TRISTE.containsMatchIn(Explorar.llano(texto))

    /** De las efemérides de Wikipedia quedan las buenas noticias, primero las de acá. */
    fun efemerides(todas: List<Hallazgo>): List<Hallazgo> = todas.filter { alegre(it.texto) && it.texto.length in 40..LARGO }
        .mapNotNull { h -> Explorar.llano(h.texto).let { t -> if (CERCA.containsMatchIn(t)) h to 0 else if (LINDO.containsMatchIn(t)) h to 1 else null } }
        .sortedBy { it.second }.map { it.first }.take(12)

    private val AJENO = Regex("^=+ *(referencias|notas|bibliografia|enlaces externos|vease tambien|fuentes|galeria|citas|obras|publicaciones|filmografia|discografia|descendencia|muerte|fallecimiento)")

    /** Parte un artículo largo en datos cortos que se entienden sueltos. El comienzo se saltea: ya se contó. */
    fun partes(articulo: String): List<String> {
        var sirve = false
        return articulo.lines().mapNotNull { r ->
            if (r.startsWith("=")) { sirve = !AJENO.containsMatchIn(r.lowercase().let(Explorar::llano).let { "= $it" }); return@mapNotNull null }
            if (!sirve || r.length < 90 || r.trimStart().firstOrNull()?.isLetter() != true) null
            else recortar(r).takeIf { it.length >= 60 && it.endsWith('.') && alegre(it) && !SUELTO.containsMatchIn(it) }
        }.take(10)
    }
    /** Empieza hablando de algo que se dijo antes: solo, no se entiende. */
    private val SUELTO = Regex("^(Este|Esta|Estos|Estas|Ese|Esa|Dicho|Dicha|También|Además|Sin embargo|Luego|Después|Entonces|Así|Por ello|Por eso|Pero|Asimismo|Finalmente|Allí|A pesar|No obstante|Según el mismo|Tras ello)\\b")

    /** Una o dos oraciones enteras. Si la primera ya es demasiado larga, no sirve para el oído. */
    fun recortar(texto: String): String {
        val t = Explorar.recortar(texto)
        if (t.length <= LARGO) return t
        val fin = Regex("(?<=[\\p{L}\\d]{3})\\.(?= \\p{Lu})").findAll(t.take(LARGO + 1)).lastOrNull()?.range?.first
        return if (fin != null) t.take(fin + 1) else t.take(LARGO).substringBeforeLast(' ') + "…"
    }

    /** Todo lo que hay a mano para llenar un silencio. `nombres`: a quién recuerda cada calle, por su nombre en llano. */
    data class Reserva(
        val nombres: Map<String, Hallazgo> = emptyMap(), val sigue: List<Hallazgo> = emptyList(),
        val efemerides: List<Hallazgo> = emptyList(), val curiosidades: List<Hallazgo> = emptyList(),
    )
    data class Breve(val hallazgo: Hallazgo, val texto: String)

    /**
     * Lo más propio de la cuadra primero: quién es la esquina a la que llega; después más sobre esta calle o el barrio; y
     * si no, una efeméride o una curiosidad. `dichos` va del más viejo al más nuevo; `paseo`, lo dicho en esta salida.
     */
    fun elegir(m: Momento, c: Cuadra?, r: Reserva, aqui: Aqui, dichos: List<String>, paseo: Set<String>): Breve? {
        val ya = dichos.toSet() + paseo
        fun List<Hallazgo>.nueva() = firstOrNull { it.id !in ya }
        val esquina = c?.esquina?.takeIf { m == Momento.FIN }?.let { e -> r.nombres[clave(e)]?.takeIf { it.id !in ya }?.let { e to it } }
        if (esquina != null) return esquina.let { (e, h) ->
            Breve(h.copy(donde = "Esquina con ${Guia.nombrar(e)}"), "Está llegando a la esquina con ${Guia.nombrar(e)}. Muy probablemente el nombre recuerda a ${h.titulo.substringBefore(" (")}. ${recortar(h.texto)}")
        }
        val sigue = r.sigue.firstOrNull { it.id !in ya && (it.tipo == Tipo.ZONA || Guia.misma(it.calle, aqui.calle)) }
        val fecha = r.efemerides.nueva()
        // Se alterna para que no sea siempre la misma clase de dato.
        val otra = if (paseo.size % 3 == 2) fecha ?: r.curiosidades.nueva() ?: sigue else sigue ?: (if (paseo.size % 2 == 0) r.curiosidades.nueva() ?: fecha else fecha ?: r.curiosidades.nueva())
        val h = otra ?: r.curiosidades.filter { it.id !in paseo }.minByOrNull { dichos.lastIndexOf(it.id) } ?: return null
        val entrada = when {
            h === sigue && h.tipo == Tipo.ZONA -> "Le cuento algo más de ${h.titulo.substringBefore(" (")}, por donde camina."
            h === sigue -> "Le cuento algo más de ${h.titulo.substringBefore(" (")}, el nombre de esta calle."
            h === fecha -> "Un día como hoy, en ${h.titulo}:"
            else -> "Mientras camina, una curiosidad. ${h.titulo}."
        }
        return Breve(h, "$entrada ${h.texto}")
    }
    fun clave(calle: String) = Explorar.llano(Explorar.nombrePropio(calle).ifBlank { calle })
}

/**
 * Cuidados y ánimo, siempre en positivo. Son consejos generales y prudentes, no una indicación médica: los umbrales de calor
 * son los de `Clima`; el de rayos UV (3 o más) es el que usan la OMS y los CDC para empezar a protegerse.
 */
object Cuidado {
    private const val CALOR = 26.0
    private const val MUCHO_CALOR = 32.0
    private const val UV = 3.0
    private const val MEDICO = "Si su médico le puso un límite a los líquidos, respételo."

    private fun grados(h: HoraClima) = "Hay ${h.temperatura.roundToInt()} grados" + if (h.sensacion - h.temperatura >= 2) ", y se sienten ${h.sensacion.roundToInt()}. " else ". "

    /** Lo que se oye al salir. Sin pronóstico no se habla del tiempo: alcanza con el agua y el ritmo. */
    fun saludo(h: HoraClima?): String = "¡Qué bueno que salió a caminar! " + when {
        h == null -> "Lleve un poco de agua. "
        h.codigo >= 95 -> "Pero hay tormenta: mejor espere bajo techo y salga cuando pase. "
        h.sensacion >= MUCHO_CALOR -> grados(h) + "Con tanto calor, hoy conviene una vuelta corta y por la sombra, o salir cuando refresque. Lleve agua y tome de a traguitos, aunque no tenga sed. $MEDICO " + sol(h)
        h.sensacion >= CALOR -> grados(h) + "Lleve agua y tome de a traguitos. $MEDICO " + sol(h)
        h.sensacion <= 8 -> grados(h) + "Está fresco: abríguese bien y arranque despacio, para entrar en calor. " + sol(h)
        else -> grados(h) + "Lleve un poco de agua. " + sol(h)
    } + (if (h != null && h.codigo < 95 && h.probLluvia >= 30) "Puede llover: lleve paraguas. " else "") + "Vaya a su ritmo. Yo voy con usted."

    private fun sol(h: HoraClima) = if (h.uv < UV) "" else "El sol está ${if (h.uv >= 6) "fuerte" else "para cuidarse"}: póngase protector y gorra, y elija la vereda de la sombra. "

    /** Cada cuántos minutos se recuerda. Con calor, más seguido. */
    fun cada(h: HoraClima?): Int = when { h == null -> 30; h.sensacion >= 28 -> 12; h.sensacion >= CALOR || h.uv >= UV -> 20; else -> 30 }

    fun recordatorio(h: HoraClima?, vez: Int): String {
        val calor = h != null && h.sensacion >= CALOR
        val sol = h != null && h.uv >= UV
        val opciones = listOfNotNull(
            if (calor) "Buen momento para un traguito de agua. Va muy bien." else "Va muy bien. Si tiene agua, tome un traguito.",
            if (sol) "¿Va por la sombra? Si puede, cambie de vereda: el sol está para cuidarse, y se camina más lindo." else null,
            "Si ve un banco, dese el gusto de sentarse un ratito${if (calor) " a la sombra" else ""}. Descansar también es parte del paseo.",
            if (calor) "¿Cómo se siente? Si nota mareo o mucho cansancio, pare a la sombra, tome agua y pida ayuda. Si está bien, seguimos." else "Afloje los hombros y respire hondo. Lo está haciendo muy bien.",
            if (sol && vez >= 4) "Ya lleva un buen rato al aire libre. Si trajo protector, es hora de ponerse otra vez." else null,
        )
        return opciones[vez % opciones.size]
    }

    /** Por cada mil pasos, y al llegar a la meta del día. */
    fun animo(antes: Int, ahora: Int, hoyAntes: Int, hoy: Int, meta: Int): String? = when {
        hoyAntes < meta && hoy >= meta -> "¡Muy bien! Llegó a su meta de hoy: $meta pasos. Lo que siga es puro gusto."
        ahora / 1000 > antes / 1000 -> "¡Qué bien! Ya lleva ${ahora / 1000 * 1000} pasos en este paseo."
        else -> null
    }
}
